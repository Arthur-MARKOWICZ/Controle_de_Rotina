package com.controlerotina.integracao.github.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import com.controlerotina.integracao.github.GithubAppProperties;
import com.controlerotina.integracao.github.entity.GithubInstalacao;
import com.controlerotina.integracao.github.entity.GithubSugestao;
import com.controlerotina.integracao.github.entity.StatusGithubSugestao;
import com.controlerotina.integracao.github.repository.GithubInstalacaoRepository;
import com.controlerotina.integracao.github.repository.GithubSugestaoRepository;
import com.controlerotina.integracao.github.repository.GithubWebhookDeliveryRepository;
import com.controlerotina.integracao.github.webhook.GithubWebhookAssinatura;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubWebhookAssinaturaInvalidaException;
import com.controlerotina.shared.exception.GithubWebhookRequestInvalidaException;
import com.controlerotina.shared.exception.TarefaBloqueadaException;
import com.controlerotina.tarefa.dto.AtualizarTarefaRequest;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.tarefa.service.TarefaExecucaoAvulsaService;
import com.controlerotina.tarefa.service.TarefaService;
import com.controlerotina.execucao.dto.ResultadoConclusao;
import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.xp.service.XpConcessaoService;

class GithubWebhookServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-01T15:00:00Z");
    private static final String SECRET = "segredo-unitario";
    private static final String APP_ID = "4242";
    private static final UUID USUARIO = UUID.randomUUID();
    private static final UUID PROJETO_ID = UUID.randomUUID();
    private static final long INSTALLATION = 99L;
    private static final long REPO_ID = 10L;

    private GithubWebhookDeliveryRepository deliveryRepository;
    private GithubInstalacaoRepository instalacaoRepository;
    private ProjetoRepository projetoRepository;
    private TarefaRepository tarefaRepository;
    private GithubSugestaoRepository sugestaoRepository;
    private TarefaService tarefaService;
    private TarefaExecucaoAvulsaService avulsoService;
    private GithubWebhookService service;
    private GithubInstalacao instalacao;
    private Projeto projeto;

    @BeforeEach
    void setUp() {
        deliveryRepository = Mockito.mock(GithubWebhookDeliveryRepository.class);
        instalacaoRepository = Mockito.mock(GithubInstalacaoRepository.class);
        projetoRepository = Mockito.mock(ProjetoRepository.class);
        tarefaRepository = Mockito.mock(TarefaRepository.class);
        sugestaoRepository = Mockito.mock(GithubSugestaoRepository.class);
        tarefaService = Mockito.mock(TarefaService.class);
        avulsoService = Mockito.mock(TarefaExecucaoAvulsaService.class);
        GithubAppProperties properties = new GithubAppProperties(APP_ID, "slug", "chave", SECRET, null);
        service = new GithubWebhookService(
                properties,
                deliveryRepository,
                instalacaoRepository,
                projetoRepository,
                tarefaRepository,
                sugestaoRepository,
                tarefaService,
                avulsoService,
                Clock.fixed(AGORA, ZoneOffset.UTC),
                Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)
        );
        instalacao = new GithubInstalacao(UUID.randomUUID(), USUARIO, INSTALLATION, "dono", AGORA);
        projeto = new Projeto(PROJETO_ID, USUARIO, "App", null, StatusProjeto.ATIVO, AGORA, AGORA);
        projeto.ligarRepoGithub(REPO_ID, "dono/app", AGORA);
        when(deliveryRepository.registrarSeNovo(any(), any())).thenReturn(1);
        when(instalacaoRepository.findByInstallationId(INSTALLATION)).thenReturn(Optional.of(instalacao));
        when(projetoRepository.findByUsuarioIdAndGithubRepoId(USUARIO, REPO_ID)).thenReturn(Optional.of(projeto));
    }

    @Test
    void deveCriarSugestaoPendenteComTituloECorpoTruncados() {
        String titulo = "T".repeat(200);
        String corpo = "C".repeat(3000);
        receberIssuesOpened(payloadIssue(titulo, corpo, null, null));

        ArgumentCaptor<GithubSugestao> captor = ArgumentCaptor.forClass(GithubSugestao.class);
        verify(sugestaoRepository).save(captor.capture());
        GithubSugestao salva = captor.getValue();
        assertThat(salva.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(salva.getProjetoId()).isEqualTo(PROJETO_ID);
        assertThat(salva.getGithubIssueId()).isEqualTo(999L);
        assertThat(salva.getGithubIssueNumero()).isEqualTo(42);
        assertThat(salva.getTitulo()).hasSize(120);
        assertThat(salva.getCorpo()).hasSize(2000);
        assertThat(salva.getStatus()).isEqualTo(StatusGithubSugestao.PENDENTE);
    }

    @Test
    void deveUsarCorpoPadraoQuandoVazio() {
        receberIssuesOpened(payloadIssue("Issue", "", null, null));

        ArgumentCaptor<GithubSugestao> captor = ArgumentCaptor.forClass(GithubSugestao.class);
        verify(sugestaoRepository).save(captor.capture());
        assertThat(captor.getValue().getCorpo()).isEqualTo("(sem descrição)");
    }

    @Test
    void naoDeveCriarSugestaoQuandoIssueVeioDoApp() {
        receberIssuesOpened(payloadIssue("Bot", "x", null, Long.parseLong(APP_ID)));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void naoDeveCriarSugestaoQuandoTarefaApagadaJaTemAIssue() {
        when(tarefaRepository.existsByUsuarioIdAndGithubIssueId(USUARIO, 999L)).thenReturn(true);

        receberIssuesOpened(payloadIssue("Issue", "corpo", null, null));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void naoDeveCriarSugestaoQuandoTarefaJaLigadaPorRepoENumero() {
        when(tarefaRepository.existsByUsuarioIdAndGithubRepoAndGithubIssueNumero(USUARIO, "dono/app", 42))
                .thenReturn(true);

        receberIssuesOpened(payloadIssue("Issue", "corpo", null, null));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void deveAtualizarSoNomeDoRepoQuandoRenomeado() {
        receberIssuesOpened(payloadIssueComRepo("dono/novo", "Issue", "corpo"));

        assertThat(projeto.getGithubRepo()).isEqualTo("dono/novo");
        assertThat(projeto.getGithubRepoId()).isEqualTo(REPO_ID);
        verify(projetoRepository).save(projeto);
        verify(sugestaoRepository).save(any());
    }

    @Test
    void naoDeveCriarSugestaoQuandoRepoSemProjeto() {
        when(projetoRepository.findByUsuarioIdAndGithubRepoId(USUARIO, REPO_ID)).thenReturn(Optional.empty());

        receberIssuesOpened(payloadIssue("Issue", "corpo", null, null));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void naoDeveCriarSugestaoQuandoJaExisteDescartada() {
        when(sugestaoRepository.existsByUsuarioIdAndGithubIssueId(USUARIO, 999L)).thenReturn(true);

        receberIssuesOpened(payloadIssue("Issue", "corpo", null, null));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void naoDeveCriarSugestaoQuandoEPullRequest() {
        receberIssuesOpened(payloadIssue("PR", "corpo", true, null));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void deveLimparInstalacaoDeletedPreservandoAceita() {
        String body = """
                {"action":"deleted","installation":{"id":%d}}
                """.formatted(INSTALLATION);

        receber("installation", body);

        verify(projetoRepository).desligarReposGithub(USUARIO, AGORA);
        verify(sugestaoRepository).deleteByUsuarioIdAndStatus(USUARIO, StatusGithubSugestao.PENDENTE);
        verify(instalacaoRepository).delete(instalacao);
        verifyNoInteractions(tarefaRepository);
    }

    @Test
    void instalacaoDeletedDesconhecidaDeveSerNoOp() {
        when(instalacaoRepository.findByInstallationId(INSTALLATION)).thenReturn(Optional.empty());
        String body = """
                {"action":"deleted","installation":{"id":%d}}
                """.formatted(INSTALLATION);

        receber("installation", body);

        verify(projetoRepository, never()).desligarReposGithub(any(), any());
        verify(sugestaoRepository, never()).deleteByUsuarioIdAndStatus(any(), any());
        verify(instalacaoRepository, never()).delete(any());
    }

    @Test
    void deveDesligarSoReposRemovidosEApagarPendentesDeles() {
        when(projetoRepository.findByUsuarioIdAndGithubRepoIdIn(eq(USUARIO), eq(List.of(REPO_ID))))
                .thenReturn(List.of(projeto));

        String body = """
                {"action":"removed","installation":{"id":%d},"repositories_removed":[{"id":%d,"full_name":"dono/app"}]}
                """.formatted(INSTALLATION, REPO_ID);

        receber("installation_repositories", body);

        verify(sugestaoRepository).deleteByUsuarioIdAndStatusAndProjetoIdIn(
                USUARIO, StatusGithubSugestao.PENDENTE, List.of(PROJETO_ID));
        verify(projetoRepository).desligarReposGithubPorIds(USUARIO, List.of(REPO_ID), AGORA);
        verify(projetoRepository, never()).desligarReposGithub(any(), any());
    }

    @Test
    void removedSemListaDeReposDeveSerNoOp() {
        String body = """
                {"action":"removed","installation":{"id":%d}}
                """.formatted(INSTALLATION);

        receber("installation_repositories", body);

        verify(projetoRepository, never()).desligarReposGithubPorIds(any(), any(), any());
        verify(sugestaoRepository, never()).deleteByUsuarioIdAndStatusAndProjetoIdIn(any(), any(), any());
    }

    @Test
    void deveRejeitarAssinaturaInvalidaSemEfeito() {
        byte[] corpo = "{}".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> service.receber(corpo, "sha256=deadbeef", "d1", "issues"))
                .isInstanceOf(GithubWebhookAssinaturaInvalidaException.class);

        verifyNoInteractions(deliveryRepository, sugestaoRepository, instalacaoRepository);
    }

    @Test
    void deveRejeitarSemDelivery() {
        byte[] corpo = "{}".getBytes(StandardCharsets.UTF_8);
        String assinatura = GithubWebhookAssinatura.assinar(corpo, SECRET);

        assertThatThrownBy(() -> service.receber(corpo, assinatura, null, "issues"))
                .isInstanceOf(GithubWebhookRequestInvalidaException.class);

        verifyNoInteractions(deliveryRepository);
    }

    @Test
    void redeliveryNaoDeveDespacharDeNovo() {
        when(deliveryRepository.registrarSeNovo(any(), any())).thenReturn(0);
        String body = payloadIssue("Issue", "corpo", null, null);

        receber("issues", body);

        verify(sugestaoRepository, never()).save(any());
        verify(instalacaoRepository, never()).findByInstallationId(anyLong());
    }

    @Test
    void deveRejeitarDeliveryEmBranco() {
        byte[] corpo = "{}".getBytes(StandardCharsets.UTF_8);
        String assinatura = GithubWebhookAssinatura.assinar(corpo, SECRET);

        assertThatThrownBy(() -> service.receber(corpo, assinatura, "  ", "issues"))
                .isInstanceOf(GithubWebhookRequestInvalidaException.class);
        verifyNoInteractions(deliveryRepository);
    }

    @Test
    void deveRejeitarJsonInvalido() {
        byte[] corpo = "{nao-json".getBytes(StandardCharsets.UTF_8);
        String assinatura = GithubWebhookAssinatura.assinar(corpo, SECRET);

        assertThatThrownBy(() -> service.receber(corpo, assinatura, "d-json", "issues"))
                .isInstanceOf(GithubWebhookRequestInvalidaException.class)
                .hasMessageContaining("JSON");
        verifyNoInteractions(deliveryRepository);
    }

    @Test
    void deveRejeitarJsonQueNaoEObjeto() {
        byte[] corpo = "[1,2]".getBytes(StandardCharsets.UTF_8);
        String assinatura = GithubWebhookAssinatura.assinar(corpo, SECRET);

        assertThatThrownBy(() -> service.receber(corpo, assinatura, "d-arr", "issues"))
                .isInstanceOf(GithubWebhookRequestInvalidaException.class);
        verifyNoInteractions(deliveryRepository);
    }

    @Test
    void eventoNuloOuEmBrancoDeveSerNoOpAposDelivery() {
        receber(null, "{\"action\":\"opened\"}");
        receber("  ", "{\"action\":\"opened\"}");

        verify(sugestaoRepository, never()).save(any());
        verify(instalacaoRepository, never()).findByInstallationId(anyLong());
    }

    @Test
    void eventoDesconhecidoOuActionNaoTratadaDeveSerNoOp() {
        receber("ping", "{\"action\":\"opened\"}");
        receber("issues", "{\"action\":\"edited\"}");
        receber("installation", "{\"action\":\"created\",\"installation\":{\"id\":99}}");
        receber("installation_repositories",
                "{\"action\":\"added\",\"installation\":{\"id\":99},\"repositories_removed\":[]}");

        verify(sugestaoRepository, never()).save(any());
        verify(tarefaService, never()).atualizar(any(), any(), any());
        verify(projetoRepository, never()).desligarReposGithub(any(), any());
        verify(projetoRepository, never()).desligarReposGithubPorIds(any(), any(), any());
    }

    @Test
    void deveConcluirTarefaVinculadaQuandoIssueFecha() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.PENDENTE);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(tarefa));

        receberIssuesClosed(payloadIssueClosed(null));

        ArgumentCaptor<AtualizarTarefaRequest> captor = ArgumentCaptor.forClass(AtualizarTarefaRequest.class);
        verify(tarefaService).atualizar(eq(USUARIO), eq(tarefa.getId()), captor.capture());
        assertThat(captor.getValue().status()).isEqualTo(StatusTarefa.FINALIZADA);
        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void closedEmPullRequestDeveSerNoOp() {
        receberIssuesClosed(payloadIssueClosed(true));

        verify(tarefaService, never()).atualizar(any(), any(), any());
        verify(tarefaRepository, never()).findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(any(), any());
    }

    @Test
    void closedComInstalacaoDesconhecidaDeveSerNoOp() {
        when(instalacaoRepository.findByInstallationId(INSTALLATION)).thenReturn(Optional.empty());

        receberIssuesClosed(payloadIssueClosed(null));

        verify(tarefaService, never()).atualizar(any(), any(), any());
        verify(tarefaRepository, never()).findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(any(), any());
    }

    @Test
    void closedSemTarefaVinculadaDeveSerNoOp() {
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.empty());
        when(tarefaRepository.findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull(
                USUARIO, "dono/app", 42))
                .thenReturn(Optional.empty());

        receberIssuesClosed(payloadIssueClosed(null));

        verify(tarefaService, never()).atualizar(any(), any(), any());
        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void closedComTarefaJaFinalizadaDeveSerNoOp() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.FINALIZADA);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(tarefa));

        receberIssuesClosed(payloadIssueClosed(null));

        verify(tarefaService, never()).atualizar(any(), any(), any());
    }

    @Test
    void closedComTarefaSoftDeletedDeveSerNoOp() {
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.empty());
        when(tarefaRepository.findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull(
                USUARIO, "dono/app", 42))
                .thenReturn(Optional.empty());

        receberIssuesClosed(payloadIssueClosed(null));

        verify(tarefaService, never()).atualizar(any(), any(), any());
    }

    @Test
    void redeliveryDeClosedNaoDeveConcluirDeNovo() {
        when(deliveryRepository.registrarSeNovo(any(), any())).thenReturn(0);

        receberIssuesClosed(payloadIssueClosed(null));

        verify(tarefaService, never()).atualizar(any(), any(), any());
        verify(instalacaoRepository, never()).findByInstallationId(anyLong());
    }

    @Test
    void closedComTarefaBloqueadaPorEsperaDeveSerNoOp() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.PENDENTE);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(tarefa));
        doThrow(new TarefaBloqueadaException(tarefa.getId()))
                .when(tarefaService).atualizar(eq(USUARIO), eq(tarefa.getId()), any());

        receberIssuesClosed(payloadIssueClosed(null));

        verify(tarefaService).atualizar(eq(USUARIO), eq(tarefa.getId()), any());
        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.PENDENTE);
    }

    @Test
    void closedComRestanteDeveCreditarTempoSemAtualizarStatusManualmente() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.PENDENTE);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(tarefa));
        when(avulsoService.concluirRestante(USUARIO, tarefa.getId()))
                .thenReturn(Optional.of(resultadoConclusao()));

        receberIssuesClosed(payloadIssueClosed(null));

        verify(avulsoService).concluirRestante(USUARIO, tarefa.getId());
        verify(tarefaService, never()).atualizar(any(), any(), any());
    }

    @Test
    void closedSemRestanteDeveCairNoFallbackDeStatus() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.EM_PROGRESSO);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(tarefa));
        when(avulsoService.concluirRestante(USUARIO, tarefa.getId())).thenReturn(Optional.empty());

        receberIssuesClosed(payloadIssueClosed(null));

        verify(tarefaService).atualizar(eq(USUARIO), eq(tarefa.getId()), any());
    }

    @Test
    void closedComTarefaJaFinalizadaNaoDeveCreditarTempo() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.FINALIZADA);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(tarefa));

        receberIssuesClosed(payloadIssueClosed(null));

        verifyNoInteractions(avulsoService);
    }

    @Test
    void redeliveryDeClosedNaoDeveCreditarTempoDeNovo() {
        when(deliveryRepository.registrarSeNovo(any(), any())).thenReturn(0);

        receberIssuesClosed(payloadIssueClosed(null));

        verifyNoInteractions(avulsoService);
    }

    @Test
    void closedEmPullRequestOuInstalacaoDesconhecidaNaoDeveCreditarTempo() {
        receberIssuesClosed(payloadIssueClosed(true));
        when(instalacaoRepository.findByInstallationId(INSTALLATION)).thenReturn(Optional.empty());
        receberIssuesClosed(payloadIssueClosed(null));

        verifyNoInteractions(avulsoService);
    }

    @Test
    void closedComTarefaApagadaOuDeOutroUsuarioNaoDeveCreditarTempo() {
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.empty());
        when(tarefaRepository.findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull(
                USUARIO, "dono/app", 42)).thenReturn(Optional.empty());

        receberIssuesClosed(payloadIssueClosed(null));

        verifyNoInteractions(avulsoService);
        verify(tarefaService, never()).atualizar(any(), any(), any());
    }

    @Test
    void closedComTarefaBloqueadaNaoDeveCreditarTempoESeguirFallback() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.PENDENTE);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(tarefa));
        when(avulsoService.concluirRestante(USUARIO, tarefa.getId())).thenReturn(Optional.empty());
        doThrow(new TarefaBloqueadaException(tarefa.getId()))
                .when(tarefaService).atualizar(eq(USUARIO), eq(tarefa.getId()), any());

        receberIssuesClosed(payloadIssueClosed(null));

        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.PENDENTE);
    }

    @Test
    void closedComTarefaCanceladaDeveSerNoOpSemFinalizar() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.CANCELADA);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(tarefa));

        receberIssuesClosed(payloadIssueClosed(null));

        verifyNoInteractions(avulsoService);
        verify(tarefaService, never()).atualizar(any(), any(), any());
        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.CANCELADA);
    }

    private static ResultadoConclusao resultadoConclusao() {
        return new ResultadoConclusao(
                Execucao.concluirDiretoNova(UUID.randomUUID(), USUARIO, UUID.randomUUID(), AGORA),
                new XpConcessaoService.ResultadoConcessao(10, List.of(), 10, null));
    }

    @Test
    void closedComPayloadIncompletoDeveSerNoOp() {
        receberIssuesClosed("""
                {
                  "action":"closed",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"dono/app"},
                  "issue":{"title":"x","html_url":"https://github.com/dono/app/issues/1"}
                }
                """.formatted(INSTALLATION, REPO_ID));

        verify(tarefaService, never()).atualizar(any(), any(), any());
    }

    @Test
    void closedDeveConcluirPorFallbackRepoENumeroQuandoIdNaoAcha() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.EM_PROGRESSO);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.empty());
        when(tarefaRepository.findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull(
                USUARIO, "dono/app", 42))
                .thenReturn(Optional.of(tarefa));

        receberIssuesClosed(payloadIssueClosed(null));

        verify(tarefaService).atualizar(eq(USUARIO), eq(tarefa.getId()), any());
    }

    @Test
    void closedEmPaiDeveCascatearFinalizadaNosFilhosComoAtualizar() {
        Tarefa pai = tarefaVinculada(StatusTarefa.PENDENTE);
        Tarefa filho = new Tarefa(
                UUID.randomUUID(), USUARIO, "Filho", "", Prioridade.MEDIA, null,
                StatusTarefa.PENDENTE, 30, AGORA, AGORA);
        filho.definirParentId(pai.getId());

        com.controlerotina.pendencia.service.EsperaService esperaService =
                Mockito.mock(com.controlerotina.pendencia.service.EsperaService.class);
        com.controlerotina.tag.service.TagVinculoService tagVinculoService =
                Mockito.mock(com.controlerotina.tag.service.TagVinculoService.class);
        com.controlerotina.objetivo.service.ObjetivoVinculoService objetivoVinculoService =
                Mockito.mock(com.controlerotina.objetivo.service.ObjetivoVinculoService.class);
        com.controlerotina.execucao.repository.ExecucaoRepository execucaoRepository =
                Mockito.mock(com.controlerotina.execucao.repository.ExecucaoRepository.class);
        when(tarefaRepository.findByIdAndUsuarioId(pai.getId(), USUARIO)).thenReturn(Optional.of(pai));
        when(tarefaRepository.findByParentIdAndDeletedAtIsNull(pai.getId())).thenReturn(List.of(filho));
        when(tarefaRepository.existsByParentIdAndDeletedAtIsNull(pai.getId())).thenReturn(true);
        when(tagVinculoService.listarTagsTarefa(pai.getId())).thenReturn(List.of());
        when(objetivoVinculoService.listarObjetivosTarefa(pai.getId())).thenReturn(List.of());
        when(esperaService.enriquecerTarefas(eq(USUARIO), any()))
                .thenReturn(com.controlerotina.pendencia.dto.EsperasDeOrigem.vazio());
        when(execucaoRepository.somarDuracaoMinutosPorTarefaEStatus(any(), any(), any()))
                .thenReturn(0L);

        TarefaService tarefaServiceReal = new TarefaService(
                tarefaRepository,
                projetoRepository,
                Mockito.mock(com.controlerotina.planner.service.PropostaGeracaoService.class),
                execucaoRepository,
                tagVinculoService,
                objetivoVinculoService,
                Mockito.mock(com.controlerotina.decidir.repository.ItemDecidirRepository.class),
                esperaService,
                Mockito.mock(com.controlerotina.tarefa.service.TarefaRecorrenciaService.class),
                Clock.fixed(AGORA, ZoneOffset.UTC),
                e -> { }
        );
        GithubWebhookService comCascata = new GithubWebhookService(
                new GithubAppProperties(APP_ID, "slug", "chave", SECRET, null),
                deliveryRepository,
                instalacaoRepository,
                projetoRepository,
                tarefaRepository,
                sugestaoRepository,
                tarefaServiceReal,
                avulsoService,
                Clock.fixed(AGORA, ZoneOffset.UTC),
                Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)
        );
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(pai));

        receberCom(comCascata, "issues", payloadIssueClosed(null));

        assertThat(pai.getStatus()).isEqualTo(StatusTarefa.FINALIZADA);
        assertThat(filho.getStatus()).isEqualTo(StatusTarefa.FINALIZADA);
    }

    @Test
    void closedNaoDeveFiltrarPerformedViaGithubApp() {
        Tarefa tarefa = tarefaVinculada(StatusTarefa.PENDENTE);
        when(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(USUARIO, 999L))
                .thenReturn(Optional.of(tarefa));

        receberIssuesClosed(payloadIssueClosedComViaApp(Long.parseLong(APP_ID)));

        verify(tarefaService).atualizar(eq(USUARIO), eq(tarefa.getId()), any());
    }

    @Test
    void naoDeveCriarSugestaoQuandoIssueAusenteOuNaoObjeto() {
        receberIssuesOpened("""
                {"action":"opened","installation":{"id":%d},"repository":{"id":%d,"full_name":"dono/app"}}
                """.formatted(INSTALLATION, REPO_ID));
        receberIssuesOpened("""
                {"action":"opened","installation":{"id":%d},"repository":{"id":%d,"full_name":"dono/app"},"issue":[]}
                """.formatted(INSTALLATION, REPO_ID));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void pullRequestNuloNaoDeveBloquearSugestao() {
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"dono/app"},
                  "issue":{
                    "id":999,"number":42,"title":"Issue","body":"ok",
                    "html_url":"https://github.com/dono/app/issues/42",
                    "pull_request":null
                  }
                }
                """.formatted(INSTALLATION, REPO_ID));

        verify(sugestaoRepository).save(any());
    }

    @Test
    void performedViaAppSemIdNaoBloqueiaSugestao() {
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"dono/app"},
                  "issue":{
                    "id":999,"number":42,"title":"Issue","body":"corpo",
                    "html_url":"https://github.com/dono/app/issues/42",
                    "performed_via_github_app":{}
                  }
                }
                """.formatted(INSTALLATION, REPO_ID));

        verify(sugestaoRepository).save(any());
    }

    @Test
    void appIdConfigEmBrancoNaoTrataComoNossoApp() {
        receberCom(novoService(new GithubAppProperties("  ", "slug", "chave", SECRET, null)),
                "issues", payloadIssue("Issue", "corpo", null, 7L));
        verify(sugestaoRepository).save(any());
    }

    @Test
    void appIdConfigNaoNumericoNaoTrataComoNossoApp() {
        receberCom(novoService(new GithubAppProperties("abc", "slug", "chave", SECRET, null)),
                "issues", payloadIssue("Issue", "corpo", null, 7L));
        verify(sugestaoRepository).save(any());
    }

    @Test
    void appIdDiferenteDoNossoNaoBloqueiaSugestao() {
        receberIssuesOpened(payloadIssue("Issue", "corpo", null, 7777L));
        verify(sugestaoRepository).save(any());
    }

    @Test
    void naoDeveCriarSugestaoQuandoInstalacaoAusenteOuSemId() {
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "repository":{"id":%d,"full_name":"dono/app"},
                  "issue":{"id":999,"number":42,"title":"t","body":"b","html_url":"https://github.com/dono/app/issues/42"}
                }
                """.formatted(REPO_ID));
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "installation":{"id":"x"},
                  "repository":{"id":%d,"full_name":"dono/app"},
                  "issue":{"id":999,"number":42,"title":"t","body":"b","html_url":"https://github.com/dono/app/issues/42"}
                }
                """.formatted(REPO_ID));

        verify(sugestaoRepository, never()).save(any());
        verify(instalacaoRepository, never()).findByInstallationId(anyLong());
    }

    @Test
    void naoDeveCriarSugestaoQuandoRepositoryAusenteOuSemId() {
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "installation":{"id":%d},
                  "issue":{"id":999,"number":42,"title":"t","body":"b","html_url":"https://github.com/dono/app/issues/42"}
                }
                """.formatted(INSTALLATION));
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "installation":{"id":%d},
                  "repository":{"full_name":"dono/app"},
                  "issue":{"id":999,"number":42,"title":"t","body":"b","html_url":"https://github.com/dono/app/issues/42"}
                }
                """.formatted(INSTALLATION));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void naoDeveCriarSugestaoQuandoCamposDaIssueFaltam() {
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"dono/app"},
                  "issue":{"number":42,"title":"t","body":"b","html_url":"https://github.com/dono/app/issues/42"}
                }
                """.formatted(INSTALLATION, REPO_ID));
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"dono/app"},
                  "issue":{"id":999,"title":"t","body":"b","html_url":"https://github.com/dono/app/issues/42"}
                }
                """.formatted(INSTALLATION, REPO_ID));
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"dono/app"},
                  "issue":{"id":999,"number":42,"title":"t","body":"b","html_url":"   "}
                }
                """.formatted(INSTALLATION, REPO_ID));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void fullNameEmBrancoNaoSincronizaMasAindaCriaSugestao() {
        receberIssuesOpened(payloadIssueComRepo("  ", "Issue", "corpo"));

        verify(projetoRepository, never()).save(any());
        verify(sugestaoRepository).save(any());
    }

    @Test
    void fullNameIgualNaoDeveSalvarProjetoDeNovo() {
        receberIssuesOpened(payloadIssueComRepo("dono/app", "Issue", "corpo"));

        verify(projetoRepository, never()).save(any());
        verify(sugestaoRepository).save(any());
    }

    @Test
    void naoDeveCriarSugestaoQuandoProjetoPerdeuGithubRepo() {
        Projeto semRepo = new Projeto(PROJETO_ID, USUARIO, "App", null, StatusProjeto.ATIVO, AGORA, AGORA);
        when(projetoRepository.findByUsuarioIdAndGithubRepoId(USUARIO, REPO_ID)).thenReturn(Optional.of(semRepo));

        receberIssuesOpened(payloadIssue("Issue", "corpo", null, null));

        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void tituloNaoStringDeveVirarVazioECorpoObjetoTambem() {
        receberIssuesOpened("""
                {
                  "action":"opened",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"dono/app"},
                  "issue":{
                    "id":999,"number":42,
                    "title":{"x":1},
                    "body":{"y":2},
                    "html_url":"https://github.com/dono/app/issues/42"
                  }
                }
                """.formatted(INSTALLATION, REPO_ID));

        ArgumentCaptor<GithubSugestao> captor = ArgumentCaptor.forClass(GithubSugestao.class);
        verify(sugestaoRepository).save(captor.capture());
        assertThat(captor.getValue().getTitulo()).isEmpty();
        assertThat(captor.getValue().getCorpo()).isEqualTo("(sem descrição)");
    }

    @Test
    void removedComListaVaziaOuIdsInvalidosDeveSerNoOpParcial() {
        receber("installation_repositories", """
                {"action":"removed","installation":{"id":%d},"repositories_removed":[]}
                """.formatted(INSTALLATION));
        receber("installation_repositories", """
                {"action":"removed","installation":{"id":%d},"repositories_removed":[{"full_name":"x/y"},{"id":"abc"}]}
                """.formatted(INSTALLATION));

        verify(projetoRepository, never()).desligarReposGithubPorIds(any(), any(), any());
    }

    @Test
    void removedComReposSemProjetosAindaDesligaPorIds() {
        when(projetoRepository.findByUsuarioIdAndGithubRepoIdIn(eq(USUARIO), eq(List.of(REPO_ID))))
                .thenReturn(List.of());

        receber("installation_repositories", """
                {"action":"removed","installation":{"id":%d},"repositories_removed":[{"id":%d}]}
                """.formatted(INSTALLATION, REPO_ID));

        verify(sugestaoRepository, never()).deleteByUsuarioIdAndStatusAndProjetoIdIn(any(), any(), any());
        verify(projetoRepository).desligarReposGithubPorIds(USUARIO, List.of(REPO_ID), AGORA);
    }

    @Test
    void truncarDeveManterStringCurta() {
        assertThat(GithubWebhookService.truncar("abc", 10)).isEqualTo("abc");
    }

    private GithubWebhookService novoService(GithubAppProperties properties) {
        return new GithubWebhookService(
                properties,
                deliveryRepository,
                instalacaoRepository,
                projetoRepository,
                tarefaRepository,
                sugestaoRepository,
                tarefaService,
                avulsoService,
                Clock.fixed(AGORA, ZoneOffset.UTC),
                Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)
        );
    }

    private void receberIssuesOpened(String body) {
        receber("issues", body);
    }

    private void receberIssuesClosed(String body) {
        receber("issues", body);
    }

    private void receber(String evento, String body) {
        receberCom(service, evento, body);
    }

    private void receberCom(GithubWebhookService alvo, String evento, String body) {
        byte[] corpo = body.getBytes(StandardCharsets.UTF_8);
        String assinatura = GithubWebhookAssinatura.assinar(corpo, SECRET);
        alvo.receber(corpo, assinatura, "delivery-" + UUID.randomUUID(), evento);
    }

    private static Tarefa tarefaVinculada(StatusTarefa status) {
        Tarefa tarefa = new Tarefa(
                UUID.randomUUID(), USUARIO, "Vinculada", "", Prioridade.MEDIA, null,
                status, 60, AGORA, AGORA);
        tarefa.vincularIssueGithub(
                "dono/app", 42, "https://github.com/dono/app/issues/42", 999L, AGORA);
        return tarefa;
    }

    private static String payloadIssueClosed(Boolean pullRequest) {
        return payloadIssueAction("closed", "dono/app", "Issue", "corpo", pullRequest, null);
    }

    private static String payloadIssueClosedComViaApp(Long viaAppId) {
        return payloadIssueAction("closed", "dono/app", "Issue", "corpo", null, viaAppId);
    }

    private static String payloadIssue(String titulo, String corpo, Boolean pullRequest, Long viaAppId) {
        return payloadIssueComRepo("dono/app", titulo, corpo, pullRequest, viaAppId);
    }

    private static String payloadIssueComRepo(String fullName, String titulo, String corpo) {
        return payloadIssueComRepo(fullName, titulo, corpo, null, null);
    }

    private static String payloadIssueComRepo(
            String fullName, String titulo, String corpo, Boolean pullRequest, Long viaAppId
    ) {
        return payloadIssueAction("opened", fullName, titulo, corpo, pullRequest, viaAppId);
    }

    private static String payloadIssueAction(
            String action, String fullName, String titulo, String corpo, Boolean pullRequest, Long viaAppId
    ) {
        return payloadIssueAction(action, fullName, titulo, corpo, pullRequest, viaAppId, "OWNER");
    }

    private static String payloadIssueAction(
            String action, String fullName, String titulo, String corpo, Boolean pullRequest, Long viaAppId,
            String authorAssociation
    ) {
        String pr = Boolean.TRUE.equals(pullRequest) ? ",\"pull_request\":{\"url\":\"https://api.github.com/pr/1\"}" : "";
        String via = viaAppId == null ? "" : ",\"performed_via_github_app\":{\"id\":%d}".formatted(viaAppId);
        String assoc = authorAssociation == null
                ? ""
                : ",\"author_association\":" + jsonString(authorAssociation);
        return """
                {
                  "action":"%s",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"%s"},
                  "issue":{
                    "id":999,
                    "number":42,
                    "title":%s,
                    "body":%s,
                    "html_url":"https://github.com/%s/issues/42"%s%s%s
                  }
                }
                """.formatted(
                action,
                INSTALLATION,
                REPO_ID,
                fullName,
                jsonString(titulo),
                jsonString(corpo),
                fullName,
                pr,
                via,
                assoc
        );
    }

    private static String jsonString(String valor) {
        return "\"" + valor.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    // ---------- criação direta da tarefa (githubCriarTarefaAuto) ----------

    @Test
    void comOpcaoLigadaDeveCriarTarefaVinculadaESemSugestao() {
        projeto.definirSyncGithub(true, false, AGORA);
        when(tarefaRepository.findMaxOrdemIrmaos(USUARIO, null)).thenReturn(4);

        receberIssuesOpened(payloadIssue("Corrigir", "detalhe", null, null));

        ArgumentCaptor<Tarefa> captor = ArgumentCaptor.forClass(Tarefa.class);
        verify(tarefaRepository).saveAndFlush(captor.capture());
        Tarefa tarefa = captor.getValue();
        assertThat(tarefa.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(tarefa.getProjetoId()).isEqualTo(PROJETO_ID);
        assertThat(tarefa.getTitulo()).isEqualTo("Corrigir");
        assertThat(tarefa.getDescricao()).isEqualTo("detalhe");
        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.PENDENTE);
        assertThat(tarefa.getPrioridade()).isEqualTo(Prioridade.MEDIA);
        assertThat(tarefa.getDuracaoMinutos()).isEqualTo(30);
        assertThat(tarefa.getOrdem()).isEqualTo(5);
        assertThat(tarefa.getGithubRepo()).isEqualTo("dono/app");
        assertThat(tarefa.getGithubIssueNumero()).isEqualTo(42);
        assertThat(tarefa.getGithubIssueId()).isEqualTo(999L);
        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void comOpcaoLigadaNaoDevePassarPeloTarefaServiceParaNaoDispararAIssueDeVolta() {
        projeto.definirSyncGithub(true, true, AGORA);

        receberIssuesOpened(payloadIssue("Corrigir", "detalhe", null, null));

        verify(tarefaRepository).saveAndFlush(any(Tarefa.class));
        verifyNoInteractions(tarefaService);
    }

    @Test
    void comOpcaoLigadaECorpoVazioDeveUsarOCorpoPadrao() {
        projeto.definirSyncGithub(true, false, AGORA);

        receberIssuesOpened(payloadIssue("Sem corpo", "", null, null));

        ArgumentCaptor<Tarefa> captor = ArgumentCaptor.forClass(Tarefa.class);
        verify(tarefaRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getDescricao()).isEqualTo("(sem descrição)");
    }

    @ParameterizedTest
    @ValueSource(strings = {"OWNER", "MEMBER", "COLLABORATOR"})
    void comOpcaoLigadaEAutorConfiavelDeveCriarTarefaSemSugestao(String associacao) {
        projeto.definirSyncGithub(true, false, AGORA);
        when(tarefaRepository.findMaxOrdemIrmaos(USUARIO, null)).thenReturn(0);

        receberIssuesOpened(payloadIssueAction("opened", "dono/app", "Corrigir", "detalhe", null, null, associacao));

        verify(tarefaRepository).saveAndFlush(any(Tarefa.class));
        verify(sugestaoRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"NONE", "CONTRIBUTOR", "FIRST_TIMER", "owner", "FIRST_TIME_CONTRIBUTOR"})
    @NullAndEmptySource
    void comOpcaoLigadaEAutorNaoConfiavelDeveCriarSugestaoSemTarefa(String associacao) {
        projeto.definirSyncGithub(true, false, AGORA);

        receberIssuesOpened(payloadIssueAction("opened", "dono/app", "Corrigir", "detalhe", null, null, associacao));

        verify(sugestaoRepository).save(any(GithubSugestao.class));
        verify(tarefaRepository, never()).saveAndFlush(any(Tarefa.class));
    }

    @Test
    void comOpcaoDesligadaDeveCriarSugestaoENaoTarefa() {
        receberIssuesOpened(payloadIssue("Corrigir", "detalhe", null, null));

        verify(sugestaoRepository).save(any(GithubSugestao.class));
        verify(tarefaRepository, never()).saveAndFlush(any(Tarefa.class));
    }

    @Test
    void comProjetoArquivadoDeveCriarSugestaoENaoTarefa() {
        projeto.definirSyncGithub(true, false, AGORA);
        projeto.arquivar(AGORA);

        receberIssuesOpened(payloadIssue("Corrigir", "detalhe", null, null));

        verify(sugestaoRepository).save(any(GithubSugestao.class));
        verify(tarefaRepository, never()).saveAndFlush(any(Tarefa.class));
    }

    @Test
    void redeliveryComIssueJaLigadaNaoDeveCriarSegundaTarefa() {
        projeto.definirSyncGithub(true, false, AGORA);
        when(tarefaRepository.existsByUsuarioIdAndGithubIssueId(USUARIO, 999L)).thenReturn(true);

        receberIssuesOpened(payloadIssue("Corrigir", "detalhe", null, null));

        verify(tarefaRepository, never()).saveAndFlush(any(Tarefa.class));
        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void comOpcaoLigadaIssueDoAppNaoDeveCriarTarefaNemSugestao() {
        projeto.definirSyncGithub(true, true, AGORA);

        receberIssuesOpened(payloadIssue("Bot", "x", null, Long.parseLong(APP_ID)));

        verify(tarefaRepository, never()).saveAndFlush(any(Tarefa.class));
        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void comOpcaoLigadaPullRequestNaoDeveCriarTarefa() {
        projeto.definirSyncGithub(true, false, AGORA);

        receberIssuesOpened(payloadIssue("PR", "x", true, null));

        verify(tarefaRepository, never()).saveAndFlush(any(Tarefa.class));
        verify(sugestaoRepository, never()).save(any());
    }

    @Test
    void corridaNaUnicidadeDoVinculoDeveTratarComoJaExisteSemSugestaoNemErro() {
        projeto.definirSyncGithub(true, false, AGORA);
        when(tarefaRepository.saveAndFlush(any(Tarefa.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("uk_tarefa_github_issue"));

        assertThatCode(() -> receberIssuesOpened(payloadIssue("Corrigir", "x", null, null)))
                .doesNotThrowAnyException();
        verify(sugestaoRepository, never()).save(any());
    }
}
