package com.controlerotina.tarefa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.PlatformTransactionManager;

import com.controlerotina.integracao.github.client.GithubAppClient;
import com.controlerotina.integracao.github.client.IssueCriada;
import com.controlerotina.integracao.github.client.RepoGithub;
import com.controlerotina.integracao.github.entity.GithubInstalacao;
import com.controlerotina.integracao.github.repository.GithubInstalacaoRepository;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubIndisponivelException;
import com.controlerotina.shared.exception.IntegracaoGithubIndisponivelException;
import com.controlerotina.shared.exception.PermissaoGithubAusenteException;
import com.controlerotina.shared.exception.ProjetoSemRepoGithubException;
import com.controlerotina.shared.exception.TarefaJaLigadaAIssueException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tarefa.dto.CriarIssueGithubRequest;
import com.controlerotina.tarefa.dto.PreviaIssueGithubResponse;
import com.controlerotina.tarefa.dto.TarefaResponse;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@ExtendWith(OutputCaptureExtension.class)
class GithubIssueTarefaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-11-26T15:00:00Z");
    private static final UUID USUARIO = UUID.randomUUID();
    private static final UUID TAREFA = UUID.randomUUID();
    private static final UUID PROJETO = UUID.randomUUID();
    private static final long INSTALACAO = 123L;
    private static final long REPO_ID = 10L;
    private static final String URL_42 = "https://github.com/dono/app/issues/42";
    private static final long ISSUE_ID_42 = 90_042L;
    private static final long ISSUE_ID_43 = 90_043L;

    private TarefaRepository tarefaRepository;
    private ProjetoRepository projetoRepository;
    private GithubInstalacaoRepository instalacaoRepository;
    private GithubAppClient client;
    private TarefaService tarefaService;
    private GithubIssueTarefaService service;

    @BeforeEach
    void setUp() {
        tarefaRepository = mock(TarefaRepository.class);
        projetoRepository = mock(ProjetoRepository.class);
        instalacaoRepository = mock(GithubInstalacaoRepository.class);
        client = mock(GithubAppClient.class);
        tarefaService = mock(TarefaService.class);
        service = new GithubIssueTarefaService(tarefaRepository, projetoRepository, instalacaoRepository, client,
                tarefaService, mock(PlatformTransactionManager.class), Clock.fixed(AGORA, ZoneOffset.UTC));

        when(client.disponivel()).thenReturn(true);
        when(instalacaoRepository.findByUsuarioId(USUARIO)).thenReturn(Optional.of(
                new GithubInstalacao(UUID.randomUUID(), USUARIO, INSTALACAO, "dono", AGORA)));
        when(projetoRepository.findByIdAndUsuarioId(PROJETO, USUARIO)).thenReturn(Optional.of(projetoComRepo(StatusProjeto.ATIVO)));
        when(client.buscarRepositorio(INSTALACAO, "dono/app")).thenReturn(new RepoGithub(REPO_ID, "dono/app", false));
    }

    // ---- prévia ----

    @Test
    void previaDeveDevolverRepoVisibilidadeETextoDaTarefa() {
        dadaTarefa(tarefa("Corrigir login", "Ver sessão expirada"));

        PreviaIssueGithubResponse previa = service.previa(USUARIO, TAREFA);

        assertThat(previa).isEqualTo(new PreviaIssueGithubResponse("dono/app", false, "Corrigir login", "Ver sessão expirada"));
    }

    @Test
    void previaDeTarefaSemDescricaoDeveTerCorpoVazio() {
        dadaTarefa(tarefa("Corrigir login", null));

        assertThat(service.previa(USUARIO, TAREFA).corpo()).isEmpty();
    }

    @Test
    void subtarefaDeveUsarOProjetoHerdado() {
        Tarefa sub = tarefa("Sub", "");
        sub.definirParentId(UUID.randomUUID());
        dadaTarefa(sub);

        assertThat(service.previa(USUARIO, TAREFA).repo()).isEqualTo("dono/app");
    }

    @Test
    void tarefaConcluidaDeveSerElegivel() {
        Tarefa concluida = tarefa("Feita", "");
        concluida.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, AGORA);
        dadaTarefa(concluida);

        assertThat(service.previa(USUARIO, TAREFA).titulo()).isEqualTo("Feita");
    }

    @Test
    void tarefaJaVinculadaDeveDar409SemChamarOGithub() {
        Tarefa vinculada = tarefa("T", "");
        vinculada.vincularIssueGithub("dono/app", 12, "https://github.com/dono/app/issues/12", 9_012L, AGORA);
        dadaTarefa(vinculada);

        assertThatThrownBy(() -> service.previa(USUARIO, TAREFA)).isInstanceOf(TarefaJaLigadaAIssueException.class);
        verify(client, never()).buscarRepositorio(anyLong(), anyString());
    }

    @Test
    void projetoArquivadoDeveDar422SemChamarOGithub() {
        dadaTarefa(tarefa("T", ""));
        when(projetoRepository.findByIdAndUsuarioId(PROJETO, USUARIO)).thenReturn(Optional.of(projetoComRepo(StatusProjeto.ARQUIVADO)));

        assertThatThrownBy(() -> service.previa(USUARIO, TAREFA)).isInstanceOf(ProjetoSemRepoGithubException.class);
        verify(client, never()).buscarRepositorio(anyLong(), anyString());
    }

    @Test
    void projetoSemRepoDeveDar422() {
        dadaTarefa(tarefa("T", ""));
        when(projetoRepository.findByIdAndUsuarioId(PROJETO, USUARIO)).thenReturn(Optional.of(
                new Projeto(PROJETO, USUARIO, "Casa", null, StatusProjeto.ATIVO, AGORA, AGORA)));

        assertThatThrownBy(() -> service.previa(USUARIO, TAREFA)).isInstanceOf(ProjetoSemRepoGithubException.class);
    }

    @Test
    void tarefaSemProjetoDeveDar422() {
        Tarefa semProjeto = new Tarefa(TAREFA, USUARIO, "T", "", Prioridade.MEDIA, null, StatusTarefa.PENDENTE, 30, AGORA, AGORA);
        dadaTarefa(semProjeto);

        assertThatThrownBy(() -> service.previa(USUARIO, TAREFA)).isInstanceOf(ProjetoSemRepoGithubException.class);
    }

    @Test
    void tarefaApagadaDeveDar404() {
        Tarefa apagada = tarefa("T", "");
        apagada.softDelete(AGORA);
        dadaTarefa(apagada);

        assertThatThrownBy(() -> service.previa(USUARIO, TAREFA)).isInstanceOf(TarefaNaoEncontradaException.class);
        verifyNoInteractions(client);
    }

    @Test
    void integracaoNaoConfiguradaDeveDar503() {
        dadaTarefa(tarefa("T", ""));
        when(client.disponivel()).thenReturn(false);

        assertThatThrownBy(() -> service.previa(USUARIO, TAREFA)).isInstanceOf(IntegracaoGithubIndisponivelException.class);
    }

    @Test
    void repoRecriadoComOutroIdDeveDar502() {
        dadaTarefa(tarefa("T", ""));
        when(client.buscarRepositorio(INSTALACAO, "dono/app")).thenReturn(new RepoGithub(99, "dono/app", false));

        assertThatThrownBy(() -> service.previa(USUARIO, TAREFA)).isInstanceOf(GithubIndisponivelException.class);
    }

    // ---- criação ----

    @Test
    void deveCriarEVincularQuandoUmaLinhaEAfetada() {
        dadaTarefa(tarefa("Corrigir login", "Ver sessão"));
        when(client.criarIssue(INSTALACAO, "dono/app", "Corrigir login", "Ver sessão"))
                .thenReturn(new IssueCriada(ISSUE_ID_42, 42, URL_42));
        when(tarefaRepository.vincularIssueSeLivre(TAREFA, USUARIO, "dono/app", 42, URL_42, ISSUE_ID_42, AGORA)).thenReturn(1);
        TarefaResponse esperada = mock(TarefaResponse.class);
        when(tarefaService.buscarPorId(USUARIO, TAREFA)).thenReturn(esperada);

        assertThat(service.criar(USUARIO, TAREFA, null)).isSameAs(esperada);
        verify(client, never()).fecharIssue(anyLong(), anyString(), anyInt());
    }

    @Test
    void textoEditadoDeveIrAoGithubSemMudarATarefa() {
        Tarefa tarefa = tarefa("Corrigir login", "anotação pessoal");
        dadaTarefa(tarefa);
        when(client.criarIssue(INSTALACAO, "dono/app", "Login expira", ""))
                .thenReturn(new IssueCriada(ISSUE_ID_42, 42, URL_42));
        when(tarefaRepository.vincularIssueSeLivre(any(), any(), any(), anyInt(), any(), anyLong(), any())).thenReturn(1);

        service.criar(USUARIO, TAREFA, new CriarIssueGithubRequest("Login expira", ""));

        verify(client).criarIssue(INSTALACAO, "dono/app", "Login expira", "");
        assertThat(tarefa.getTitulo()).isEqualTo("Corrigir login");
        assertThat(tarefa.getDescricao()).isEqualTo("anotação pessoal");
    }

    @Test
    void corridaPerdidaDeveFecharAIssueEDar409() {
        dadaTarefa(tarefa("T", ""));
        when(client.criarIssue(anyLong(), anyString(), anyString(), anyString()))
                .thenReturn(new IssueCriada(ISSUE_ID_43, 43, URL_42));
        when(tarefaRepository.vincularIssueSeLivre(any(), any(), any(), anyInt(), any(), anyLong(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.criar(USUARIO, TAREFA, null)).isInstanceOf(TarefaJaLigadaAIssueException.class);
        verify(client).fecharIssue(INSTALACAO, "dono/app", 43);
        verify(tarefaService, never()).buscarPorId(any(), any());
    }

    @Test
    void falhaAoFecharAOrfaDeveManter409ERegistrarAviso(CapturedOutput saida) {
        dadaTarefa(tarefa("T", ""));
        when(client.criarIssue(anyLong(), anyString(), anyString(), anyString()))
                .thenReturn(new IssueCriada(ISSUE_ID_43, 43, URL_42));
        when(tarefaRepository.vincularIssueSeLivre(any(), any(), any(), anyInt(), any(), anyLong(), any())).thenReturn(0);
        doThrow(new GithubIndisponivelException()).when(client).fecharIssue(INSTALACAO, "dono/app", 43);

        assertThatThrownBy(() -> service.criar(USUARIO, TAREFA, null)).isInstanceOf(TarefaJaLigadaAIssueException.class);
        assertThat(saida.getAll()).contains("Issue órfã não fechada: dono/app#43");
    }

    @Test
    void permissaoAusenteAoCriarDevePropagarSemGravar() {
        dadaTarefa(tarefa("T", ""));
        when(client.criarIssue(anyLong(), anyString(), anyString(), anyString())).thenThrow(new PermissaoGithubAusenteException());

        assertThatThrownBy(() -> service.criar(USUARIO, TAREFA, null)).isInstanceOf(PermissaoGithubAusenteException.class);
        verify(tarefaRepository, never()).vincularIssueSeLivre(any(), any(), any(), anyInt(), any(), anyLong(), any());
        verify(client, never()).fecharIssue(anyLong(), anyString(), anyInt());
    }

    @Test
    void falhaNoBancoDeveFecharAIssueERelancar() {
        dadaTarefa(tarefa("T", ""));
        when(client.criarIssue(anyLong(), anyString(), anyString(), anyString()))
                .thenReturn(new IssueCriada(ISSUE_ID_42, 42, URL_42));
        when(tarefaRepository.vincularIssueSeLivre(any(), any(), any(), anyInt(), any(), anyLong(), any()))
                .thenThrow(new DataAccessResourceFailureException("banco fora"));

        assertThatThrownBy(() -> service.criar(USUARIO, TAREFA, null)).isInstanceOf(DataAccessResourceFailureException.class);
        verify(client).fecharIssue(INSTALACAO, "dono/app", 42);
    }

    @Test
    void urlForaDoGithubDeveCompensarEDar502() {
        dadaTarefa(tarefa("T", ""));
        when(client.criarIssue(anyLong(), anyString(), anyString(), anyString()))
                .thenReturn(new IssueCriada(ISSUE_ID_42, 42, "https://evil.example/dono/app/issues/42"));

        assertThatThrownBy(() -> service.criar(USUARIO, TAREFA, null)).isInstanceOf(GithubIndisponivelException.class);
        verify(client).fecharIssue(INSTALACAO, "dono/app", 42);
        verify(tarefaRepository, never()).vincularIssueSeLivre(any(), any(), any(), anyInt(), any(), anyLong(), any());
    }

    @Test
    void tarefaDeOutroUsuarioDeveDar404SemChamarOGithub() {
        when(tarefaRepository.findByIdAndUsuarioId(TAREFA, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.criar(USUARIO, TAREFA, null)).isInstanceOf(TarefaNaoEncontradaException.class);
        verify(client, never()).criarIssue(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void deveUsarONomeCanonicoDevolvidoPeloGithub() {
        dadaTarefa(tarefa("T", ""));
        when(client.buscarRepositorio(INSTALACAO, "dono/app")).thenReturn(new RepoGithub(REPO_ID, "dono/app-novo", false));
        when(client.criarIssue(eq(INSTALACAO), eq("dono/app-novo"), anyString(), anyString()))
                .thenReturn(new IssueCriada(ISSUE_ID_42, 42, "https://github.com/dono/app-novo/issues/42"));
        when(tarefaRepository.vincularIssueSeLivre(any(), any(), eq("dono/app-novo"), anyInt(), any(), anyLong(), any()))
                .thenReturn(1);

        service.criar(USUARIO, TAREFA, null);

        verify(tarefaRepository).vincularIssueSeLivre(TAREFA, USUARIO, "dono/app-novo", 42,
                "https://github.com/dono/app-novo/issues/42", ISSUE_ID_42, AGORA);
    }

    private void dadaTarefa(Tarefa tarefa) {
        when(tarefaRepository.findByIdAndUsuarioId(TAREFA, USUARIO)).thenReturn(Optional.of(tarefa));
    }

    private static Tarefa tarefa(String titulo, String descricao) {
        Tarefa tarefa = new Tarefa(TAREFA, USUARIO, titulo, descricao, Prioridade.MEDIA, null,
                StatusTarefa.PENDENTE, 30, AGORA, AGORA);
        tarefa.definirProjetoId(PROJETO, AGORA);
        return tarefa;
    }

    private static Projeto projetoComRepo(StatusProjeto status) {
        Projeto projeto = new Projeto(PROJETO, USUARIO, "Casa", null, status, AGORA, AGORA);
        projeto.ligarRepoGithub(REPO_ID, "dono/app", AGORA);
        return projeto;
    }
}
