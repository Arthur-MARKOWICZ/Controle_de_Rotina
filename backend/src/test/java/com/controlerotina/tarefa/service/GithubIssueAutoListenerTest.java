package com.controlerotina.tarefa.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.controlerotina.integracao.github.client.RepoGithub;
import com.controlerotina.integracao.github.service.RepositorioGithubService;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubIndisponivelException;
import com.controlerotina.shared.exception.IntegracaoGithubIndisponivelException;
import com.controlerotina.shared.exception.PermissaoGithubAusenteException;
import com.controlerotina.shared.exception.ProjetoSemRepoGithubException;
import com.controlerotina.shared.exception.RepositorioForaDaInstalacaoException;
import com.controlerotina.shared.exception.TarefaJaLigadaAIssueException;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

/** Listener pós-commit: quando cria a issue, o que registra em cada falha e que nunca propaga. */
class GithubIssueAutoListenerTest {

    private static final Instant AGORA = Instant.parse("2026-12-01T15:00:00Z");
    private static final UUID USUARIO = UUID.randomUUID();
    private static final UUID PROJETO_ID = UUID.randomUUID();

    private TarefaRepository tarefaRepository;
    private ProjetoRepository projetoRepository;
    private GithubIssueTarefaService issueService;
    private RepositorioGithubService repositorios;
    private GithubIssueAutoListener listener;
    private Tarefa tarefa;
    private Projeto projeto;
    private TarefaCriadaEvent evento;

    @BeforeEach
    void setUp() {
        tarefaRepository = mock(TarefaRepository.class);
        projetoRepository = mock(ProjetoRepository.class);
        issueService = mock(GithubIssueTarefaService.class);
        repositorios = mock(RepositorioGithubService.class);
        listener = new GithubIssueAutoListener(tarefaRepository, projetoRepository, issueService, repositorios);

        tarefa = new Tarefa(UUID.randomUUID(), USUARIO, "T", "d", Prioridade.MEDIA, null,
                StatusTarefa.PENDENTE, 30, AGORA, AGORA);
        tarefa.definirProjetoId(PROJETO_ID, AGORA);
        projeto = new Projeto(PROJETO_ID, USUARIO, "P", null, StatusProjeto.ATIVO, AGORA, AGORA);
        projeto.ligarRepoGithub(10L, "dono/app", AGORA);
        projeto.definirSyncGithub(false, true, AGORA);
        evento = new TarefaCriadaEvent(USUARIO, tarefa.getId());
        when(tarefaRepository.findByIdAndUsuarioId(tarefa.getId(), USUARIO)).thenReturn(Optional.of(tarefa));
        when(projetoRepository.findByIdAndUsuarioId(PROJETO_ID, USUARIO)).thenReturn(Optional.of(projeto));
        when(repositorios.resolver(USUARIO, 10L)).thenReturn(new RepoGithub(10, "dono/app", true));
    }

    private void naoDeveCriarNemRegistrar() {
        verify(issueService, never()).criar(any(), any(), any());
        verify(tarefaRepository, never()).registrarFalhaIssueAuto(any(), any(), anyString());
        verify(repositorios, never()).resolver(any(), anyLong());
    }

    @Test
    void comOpcaoLigadaDeveCriarAIssueSemCorpoPersonalizado() {
        listener.aoCriar(evento);

        verify(issueService).criar(eq(USUARIO), eq(tarefa.getId()), isNull());
        verify(tarefaRepository, never()).registrarFalhaIssueAuto(any(), any(), anyString());
    }

    @Test
    void repoPublicoAindaDeveCriarAIssue() {
        when(repositorios.resolver(USUARIO, 10L)).thenReturn(new RepoGithub(10, "dono/app", false));

        listener.aoCriar(evento);

        verify(issueService).criar(eq(USUARIO), eq(tarefa.getId()), isNull());
        verify(tarefaRepository, never()).registrarFalhaIssueAuto(any(), any(), anyString());
    }

    @Test
    void repoForaDaInstalacaoDeveRegistrarProjetoSemRepo() {
        Mockito.when(repositorios.resolver(USUARIO, 10L)).thenThrow(new RepositorioForaDaInstalacaoException(10L));

        assertThatCode(() -> listener.aoCriar(evento)).doesNotThrowAnyException();

        verify(issueService, never()).criar(any(), any(), any());
        verify(tarefaRepository).registrarFalhaIssueAuto(tarefa.getId(), USUARIO, "PROJETO_SEM_REPO");
    }

    @Test
    void githubIndisponivelAoConferirRepoDeveRegistrarOCodigo() {
        Mockito.when(repositorios.resolver(USUARIO, 10L)).thenThrow(new GithubIndisponivelException());

        assertThatCode(() -> listener.aoCriar(evento)).doesNotThrowAnyException();

        verify(issueService, never()).criar(any(), any(), any());
        verify(tarefaRepository).registrarFalhaIssueAuto(tarefa.getId(), USUARIO, "GITHUB_INDISPONIVEL");
    }

    @Test
    void comOpcaoDesligadaNaoDeveFazerNada() {
        projeto.definirSyncGithub(true, false, AGORA);

        listener.aoCriar(evento);

        naoDeveCriarNemRegistrar();
    }

    @Test
    void tarefaSemProjetoNaoDeveFazerNada() {
        Tarefa semProjeto = new Tarefa(UUID.randomUUID(), USUARIO, "T", "d", Prioridade.MEDIA, null,
                StatusTarefa.PENDENTE, 30, AGORA, AGORA);
        when(tarefaRepository.findByIdAndUsuarioId(semProjeto.getId(), USUARIO)).thenReturn(Optional.of(semProjeto));

        listener.aoCriar(new TarefaCriadaEvent(USUARIO, semProjeto.getId()));

        naoDeveCriarNemRegistrar();
    }

    @Test
    void projetoSemRepoNaoDeveFazerNada() {
        projeto.desligarRepoGithub(AGORA);

        listener.aoCriar(evento);

        naoDeveCriarNemRegistrar();
    }

    @Test
    void tarefaJaLigadaNaoDeveFazerNada() {
        tarefa.vincularIssueGithub("dono/app", 7, "https://github.com/dono/app/issues/7", 77L, AGORA);

        listener.aoCriar(evento);

        naoDeveCriarNemRegistrar();
    }

    @Test
    void tarefaOuProjetoInexistenteNaoDeveFazerNada() {
        when(tarefaRepository.findByIdAndUsuarioId(tarefa.getId(), USUARIO)).thenReturn(Optional.empty());
        listener.aoCriar(evento);
        naoDeveCriarNemRegistrar();

        when(tarefaRepository.findByIdAndUsuarioId(tarefa.getId(), USUARIO)).thenReturn(Optional.of(tarefa));
        when(projetoRepository.findByIdAndUsuarioId(PROJETO_ID, USUARIO)).thenReturn(Optional.empty());
        listener.aoCriar(evento);
        naoDeveCriarNemRegistrar();
    }

    @Test
    void tarefaJaLigadaPorOutroCaminhoNaoDeveRegistrarFalha() {
        Mockito.doThrow(new TarefaJaLigadaAIssueException()).when(issueService).criar(any(), any(), any());

        assertThatCode(() -> listener.aoCriar(evento)).doesNotThrowAnyException();

        verify(tarefaRepository, never()).registrarFalhaIssueAuto(any(), any(), anyString());
    }

    @Test
    void permissaoAusenteDeveRegistrarOCodigoENaoPropagar() {
        Mockito.doThrow(new PermissaoGithubAusenteException()).when(issueService).criar(any(), any(), any());

        assertThatCode(() -> listener.aoCriar(evento)).doesNotThrowAnyException();

        verify(tarefaRepository).registrarFalhaIssueAuto(tarefa.getId(), USUARIO, "PERMISSAO_AUSENTE");
    }

    @Test
    void githubIndisponivelDeveRegistrarOCodigoENaoPropagar() {
        Mockito.doThrow(new GithubIndisponivelException()).when(issueService).criar(any(), any(), any());

        assertThatCode(() -> listener.aoCriar(evento)).doesNotThrowAnyException();

        verify(tarefaRepository).registrarFalhaIssueAuto(tarefa.getId(), USUARIO, "GITHUB_INDISPONIVEL");
    }

    @Test
    void integracaoIndisponivelDeveRegistrarGithubIndisponivel() {
        Mockito.doThrow(new IntegracaoGithubIndisponivelException()).when(issueService).criar(any(), any(), any());

        assertThatCode(() -> listener.aoCriar(evento)).doesNotThrowAnyException();

        verify(tarefaRepository).registrarFalhaIssueAuto(tarefa.getId(), USUARIO, "GITHUB_INDISPONIVEL");
    }

    @Test
    void projetoSemRepoNoServicoDeveRegistrarOCodigo() {
        Mockito.doThrow(new ProjetoSemRepoGithubException()).when(issueService).criar(any(), any(), any());

        assertThatCode(() -> listener.aoCriar(evento)).doesNotThrowAnyException();

        verify(tarefaRepository).registrarFalhaIssueAuto(tarefa.getId(), USUARIO, "PROJETO_SEM_REPO");
    }

    @Test
    void erroInesperadoNaoDevePropagarNemRegistrarCodigo() {
        Mockito.doThrow(new IllegalStateException("boom")).when(issueService).criar(any(), any(), any());

        assertThatCode(() -> listener.aoCriar(evento)).doesNotThrowAnyException();

        verify(tarefaRepository, never()).registrarFalhaIssueAuto(any(), any(), anyString());
    }
}
