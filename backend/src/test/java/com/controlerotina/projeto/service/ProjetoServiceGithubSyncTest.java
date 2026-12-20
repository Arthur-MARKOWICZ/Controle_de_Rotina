package com.controlerotina.projeto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import com.controlerotina.decidir.repository.ItemDecidirRepository;
import com.controlerotina.integracao.github.client.RepoGithub;
import com.controlerotina.integracao.github.service.RepositorioGithubService;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.pendencia.dto.EsperasDeOrigem;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.projeto.dto.AtualizarProjetoRequest;
import com.controlerotina.projeto.dto.ProjetoResponse;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.ConfirmacaoRepositorioPublicoAusenteException;
import com.controlerotina.shared.exception.GithubIndisponivelException;
import com.controlerotina.shared.exception.PermissaoGithubAusenteException;
import com.controlerotina.shared.exception.ProjetoNaoEncontradoException;
import com.controlerotina.shared.exception.ProjetoSemRepoGithubException;
import com.controlerotina.tag.service.TagVinculoService;

/** {@code atualizar} com as opções de sincronização automática: regras, permissão e reset ao trocar o repo. */
class ProjetoServiceGithubSyncTest {

    private static final Instant CRIADO = Instant.parse("2026-11-01T12:00:00Z");
    private static final Instant AGORA = Instant.parse("2026-11-26T03:00:00Z");
    private static final UUID USUARIO = UUID.randomUUID();
    private static final UUID PROJETO_ID = UUID.randomUUID();

    private ProjetoRepository projetoRepository;
    private RepositorioGithubService github;
    private ProjetoService service;
    private Projeto projeto;

    @BeforeEach
    void setUp() {
        projetoRepository = mock(ProjetoRepository.class);
        TagVinculoService tags = mock(TagVinculoService.class);
        ObjetivoVinculoService objetivos = mock(ObjetivoVinculoService.class);
        EsperaService esperas = mock(EsperaService.class);
        github = mock(RepositorioGithubService.class);
        service = new ProjetoService(projetoRepository, tags, objetivos, mock(ItemDecidirRepository.class),
                esperas, github, mock(PlatformTransactionManager.class), Clock.fixed(AGORA, ZoneOffset.UTC));
        projeto = new Projeto(PROJETO_ID, USUARIO, "P", null, StatusProjeto.ATIVO, CRIADO, CRIADO);
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);
        when(projetoRepository.findByIdAndUsuarioId(PROJETO_ID, USUARIO)).thenReturn(Optional.of(projeto));
        when(projetoRepository.findByUsuarioIdAndGithubRepoId(eq(USUARIO), anyLong())).thenReturn(Optional.empty());
        when(github.resolver(USUARIO, 10L)).thenReturn(new RepoGithub(10, "dono/app", true));
        when(tags.listarTagsProjeto(any())).thenReturn(List.of());
        when(objetivos.listarObjetivosProjeto(any())).thenReturn(List.of());
        when(esperas.enriquecerProjetos(eq(USUARIO), any())).thenReturn(EsperasDeOrigem.vazio());
    }

    private static AtualizarProjetoRequest sync(Boolean tarefa, Boolean issue) {
        return sync(tarefa, issue, null);
    }

    private static AtualizarProjetoRequest sync(Boolean tarefa, Boolean issue, Boolean ack) {
        return new AtualizarProjetoRequest(null, null, null, false, null, false, null, false, tarefa, issue, ack);
    }

    @Test
    void ligarSoTarefaAutoNaoDeveTocarNaOutraNemNoGithub() {
        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, sync(true, null));

        assertThat(resposta.githubCriarTarefaAuto()).isTrue();
        assertThat(resposta.githubCriarIssueAuto()).isFalse();
        verify(github, never()).exigirEscritaEmIssues(any());
    }

    @Test
    void ligarIssueAutoDeveConferirPermissaoELigarSemMexerNaOutra() {
        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, sync(null, true));

        assertThat(resposta.githubCriarIssueAuto()).isTrue();
        assertThat(resposta.githubCriarTarefaAuto()).isFalse();
        verify(github).exigirEscritaEmIssues(USUARIO);
    }

    @Test
    void opcaoAusenteDeveManterOEstadoSalvo() {
        projeto.definirSyncGithub(true, true, CRIADO);

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, sync(null, null));

        assertThat(resposta.githubCriarTarefaAuto()).isTrue();
        assertThat(resposta.githubCriarIssueAuto()).isTrue();
        verify(github, never()).exigirEscritaEmIssues(any());
    }

    @Test
    void reenviarIssueAutoJaLigadaNaoDeveDependerDoGithub() {
        projeto.definirSyncGithub(false, true, CRIADO);

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, sync(null, true));

        assertThat(resposta.githubCriarIssueAuto()).isTrue();
        verify(github, never()).exigirEscritaEmIssues(any());
        verify(github, never()).resolver(any(), anyLong());
    }

    @Test
    void desligarNaoDeveConsultarOGithub() {
        projeto.definirSyncGithub(true, true, CRIADO);

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, sync(false, false));

        assertThat(resposta.githubCriarTarefaAuto()).isFalse();
        assertThat(resposta.githubCriarIssueAuto()).isFalse();
        verify(github, never()).exigirEscritaEmIssues(any());
        verify(github, never()).resolver(any(), anyLong());
    }

    @Test
    void trocarDeRepoDeveZerarAsOpcoesSalvo() {
        projeto.definirSyncGithub(true, true, CRIADO);
        when(github.resolver(USUARIO, 11L)).thenReturn(new RepoGithub(11, "dono/site", false));
        var request = new AtualizarProjetoRequest(null, null, null, false, null, false, 11L, true, null, null);

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, request);

        assertThat(resposta.githubRepo()).isEqualTo("dono/site");
        assertThat(resposta.githubCriarTarefaAuto()).isFalse();
        assertThat(resposta.githubCriarIssueAuto()).isFalse();
    }

    @Test
    void trocarDeRepoReenviandoTarefaAutoLigadaDeveMantelaLigada() {
        when(github.resolver(USUARIO, 11L)).thenReturn(new RepoGithub(11, "dono/site", false));
        var request = new AtualizarProjetoRequest(null, null, null, false, null, false, 11L, true, true, null);

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, request);

        assertThat(resposta.githubCriarTarefaAuto()).isTrue();
        assertThat(resposta.githubRepo()).isEqualTo("dono/site");
    }

    @Test
    void ligarSemRepoDeveLancarProjetoSemRepoENaoConsultarOGithub() {
        projeto.desligarRepoGithub(CRIADO);

        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, sync(true, null)))
                .isInstanceOf(ProjetoSemRepoGithubException.class);
        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, sync(null, true)))
                .isInstanceOf(ProjetoSemRepoGithubException.class);

        assertThat(projeto.isGithubCriarTarefaAuto()).isFalse();
        verify(github, never()).exigirEscritaEmIssues(any());
    }

    @Test
    void ligarEDesligarORepoNoMesmoPedidoDeveLancarProjetoSemRepo() {
        var request = new AtualizarProjetoRequest(null, null, null, false, null, false, null, true, true, null);

        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, request))
                .isInstanceOf(ProjetoSemRepoGithubException.class);

        assertThat(projeto.getGithubRepoId()).isEqualTo(10L);
        assertThat(projeto.isGithubCriarTarefaAuto()).isFalse();
    }

    @Test
    void permissaoAusenteDeveLancar422ENaoLigar() {
        doThrow(PermissaoGithubAusenteException.aoLigar()).when(github).exigirEscritaEmIssues(USUARIO);

        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, sync(true, true)))
                .isInstanceOf(PermissaoGithubAusenteException.class)
                .satisfies(e -> assertThat(((PermissaoGithubAusenteException) e).getStatusCode().value()).isEqualTo(422));

        assertThat(projeto.isGithubCriarIssueAuto()).isFalse();
        assertThat(projeto.isGithubCriarTarefaAuto()).isFalse();
    }

    @Test
    void githubIndisponivelAoLigarDeveLancarENaoMudarNada() {
        doThrow(new GithubIndisponivelException()).when(github).exigirEscritaEmIssues(USUARIO);

        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, sync(null, true)))
                .isInstanceOf(GithubIndisponivelException.class);

        assertThat(projeto.isGithubCriarIssueAuto()).isFalse();
    }

    @Test
    void projetoDeOutroUsuarioDeveLancarNaoEncontradoSemConsultarOGithub() {
        UUID alheio = UUID.randomUUID();
        when(projetoRepository.findByIdAndUsuarioId(alheio, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.atualizar(USUARIO, alheio, sync(true, true)))
                .isInstanceOf(ProjetoNaoEncontradoException.class);
        verify(github, never()).exigirEscritaEmIssues(any());
        verify(github, never()).resolver(any(), anyLong());
    }

    @Test
    void ligarIssueAutoEmRepoPublicoComAckDeveLigar() {
        when(github.resolver(USUARIO, 10L)).thenReturn(new RepoGithub(10, "dono/app", false));

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, sync(null, true, true));

        assertThat(resposta.githubCriarIssueAuto()).isTrue();
        verify(github).exigirEscritaEmIssues(USUARIO);
        verify(github).resolver(USUARIO, 10L);
    }

    @Test
    void reenviarIssueAutoJaLigadaSemAckDeveManterLigadaSemConsultarVisibilidade() {
        projeto.definirSyncGithub(false, true, CRIADO);

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, sync(null, true));

        assertThat(resposta.githubCriarIssueAuto()).isTrue();
        verify(github, never()).exigirEscritaEmIssues(any());
        verify(github, never()).resolver(any(), anyLong());
    }

    @Test
    void ligarIssueAutoEmRepoPrivadoSemAckDeveLigar() {
        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, sync(null, true));

        assertThat(resposta.githubCriarIssueAuto()).isTrue();
        verify(github).exigirEscritaEmIssues(USUARIO);
        verify(github).resolver(USUARIO, 10L);
    }

    @Test
    void patchSemOCampoDeIssueNaoDeveExigirAck() {
        when(github.resolver(USUARIO, 10L)).thenReturn(new RepoGithub(10, "dono/app", false));

        ProjetoResponse resposta = service.atualizar(USUARIO, PROJETO_ID, sync(true, null));

        assertThat(resposta.githubCriarTarefaAuto()).isTrue();
        assertThat(resposta.githubCriarIssueAuto()).isFalse();
        verify(github, never()).exigirEscritaEmIssues(any());
        verify(github, never()).resolver(any(), anyLong());
    }

    @Test
    void ligarIssueAutoEmRepoPublicoSemAckDeveLancar422ENaoLigar() {
        when(github.resolver(USUARIO, 10L)).thenReturn(new RepoGithub(10, "dono/app", false));

        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, sync(null, true)))
                .isInstanceOf(ConfirmacaoRepositorioPublicoAusenteException.class)
                .satisfies(e -> {
                    var ex = (ConfirmacaoRepositorioPublicoAusenteException) e;
                    assertThat(ex.getStatusCode().value()).isEqualTo(422);
                    assertThat(ex.getBody().getTitle()).isEqualTo("Confirmação de repositório público ausente");
                });

        assertThat(projeto.isGithubCriarIssueAuto()).isFalse();
    }

    @Test
    void ligarIssueAutoEmRepoPublicoComAckFalseDeveLancar422ENaoLigar() {
        when(github.resolver(USUARIO, 10L)).thenReturn(new RepoGithub(10, "dono/app", false));

        assertThatThrownBy(() -> service.atualizar(USUARIO, PROJETO_ID, sync(null, true, false)))
                .isInstanceOf(ConfirmacaoRepositorioPublicoAusenteException.class)
                .satisfies(e -> assertThat(((ConfirmacaoRepositorioPublicoAusenteException) e)
                        .getBody().getTitle()).isEqualTo("Confirmação de repositório público ausente"));

        assertThat(projeto.isGithubCriarIssueAuto()).isFalse();
    }
}
