package com.controlerotina.integracao.github.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.integracao.github.ChavesGithubTeste;
import com.controlerotina.tarefa.service.TarefaExecucaoAvulsaService;
import com.controlerotina.usuario.DadosUsuarioSeeder;

/**
 * Webhook ponta a ponta: HMAC, delivery idempotente, issues.opened / issues.closed,
 * installation.deleted e installation_repositories.removed.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class GithubWebhookIT {

    private static final String SECRET = "webhook-it-secret";
    private static final String APP_ID = "4242";
    private static final Instant AGORA = Instant.parse("2026-12-01T18:00:00Z");
    private static final Instant CRIADO = Instant.parse("2026-11-01T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("app.github.app-id", () -> APP_ID);
        registry.add("app.github.slug", () -> "controle-rotina-teste");
        registry.add("app.github.private-key", ChavesGithubTeste::pemPkcs8);
        registry.add("app.github.webhook-secret", () -> SECRET);
        registry.add("app.github.api-url", () -> "https://api.github.test");
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        Relogio relogio() {
            return new Relogio();
        }
    }

    static class Relogio extends Clock {
        volatile Instant agora = AGORA;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(agora, zone);
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Relogio relogio;

    @Autowired
    TarefaExecucaoAvulsaService tarefaExecucaoAvulsaService;

    private DadosUsuarioSeeder seeder;
    private UUID usuario;
    private long installationId;
    private UUID projetoId;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        seeder = new DadosUsuarioSeeder(jdbc);
        usuario = seeder.criarUsuario("wh-" + UUID.randomUUID() + "@email.com");
        installationId = 1 + Math.abs(UUID.randomUUID().getMostSignificantBits() % 2_000_000_000L);
        jdbc.update("""
                INSERT INTO github_instalacao (id, usuario_id, installation_id, conta, created_at)
                VALUES (?, ?, ?, 'dono', ?)
                """, UUID.randomUUID(), usuario, installationId, Timestamp.from(CRIADO));
        projetoId = projeto(usuario, "ATIVO", 10L, "dono/app");
    }

    @Test
    void deveCriarSugestaoPendenteEmIssuesOpenedValido() {
        String delivery = "d-" + UUID.randomUUID();
        String body = issuesOpened(999L, 42, "Nova issue", "detalhe", "dono/app", 10L, null);

        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(contarSugestoes(usuario)).isEqualTo(1);
        Map<String, Object> sugestao = jdbc.queryForMap(
                "SELECT status, titulo, github_issue_id, github_issue_numero FROM github_sugestao WHERE usuario_id = ?",
                usuario);
        assertThat(sugestao)
                .containsEntry("status", "PENDENTE")
                .containsEntry("titulo", "Nova issue")
                .containsEntry("github_issue_id", 999L)
                .containsEntry("github_issue_numero", 42);
        assertThat(contarTarefas(usuario)).isZero();
        assertThat(contarDeliveries(delivery)).isEqualTo(1);
    }

    @Test
    void redeliveryMesmoIdNaoDeveDuplicarSugestao() {
        String delivery = "d-" + UUID.randomUUID();
        String body = issuesOpened(1001L, 7, "Uma", "corpo", "dono/app", 10L, null);

        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarSugestoes(usuario)).isEqualTo(1);
        assertThat(contarDeliveries(delivery)).isEqualTo(1);
    }

    @Test
    void eventoDesconhecidoDeveSerNoOpCom2xx() {
        String delivery = "d-" + UUID.randomUUID();
        String body = "{\"action\":\"created\",\"zen\":\"ok\"}";

        assertThat(postar(delivery, "ping", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(contarSugestoes(usuario)).isZero();
        assertThat(contarDeliveries(delivery)).isEqualTo(1);
    }

    @Test
    void instalacaoDesconhecidaEmIssuesOpenedDeveSerNoOp() {
        String delivery = "d-" + UUID.randomUUID();
        String body = issuesOpenedComInstallation(55L, 888L, 1, "x", "y", "dono/app", 10L, null);

        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(contarSugestoes(usuario)).isZero();
    }

    @Test
    void assinaturaInvalidaDeveRetornar401SemDelivery() {
        String delivery = "d-" + UUID.randomUUID();
        byte[] corpo = issuesOpened(1L, 1, "a", "b", "dono/app", 10L, null).getBytes(StandardCharsets.UTF_8);

        HttpHeaders headers = headers(delivery, "issues", "sha256=00");
        ResponseEntity<Void> resp = restTemplate.postForEntity(
                "/integracoes/github/webhook", new HttpEntity<>(corpo, headers), Void.class);

        assertThat(resp.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(contarDeliveries(delivery)).isZero();
        assertThat(contarSugestoes(usuario)).isZero();
    }

    @Test
    void semDeliveryDeveRetornar400() {
        byte[] corpo = "{}".getBytes(StandardCharsets.UTF_8);
        String assinatura = GithubWebhookAssinatura.assinar(corpo, SECRET);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Hub-Signature-256", assinatura);
        headers.set("X-GitHub-Event", "issues");

        ResponseEntity<Void> resp = restTemplate.postForEntity(
                "/integracoes/github/webhook", new HttpEntity<>(corpo, headers), Void.class);

        assertThat(resp.getStatusCode()).isEqualTo(BAD_REQUEST);
    }

    @Test
    void jsonInvalidoDeveRetornar400() {
        String delivery = "d-" + UUID.randomUUID();
        byte[] corpo = "nao-json".getBytes(StandardCharsets.UTF_8);
        String assinatura = GithubWebhookAssinatura.assinar(corpo, SECRET);

        ResponseEntity<Void> resp = restTemplate.postForEntity(
                "/integracoes/github/webhook",
                new HttpEntity<>(corpo, headers(delivery, "issues", assinatura)),
                Void.class);

        assertThat(resp.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(contarDeliveries(delivery)).isZero();
    }

    @Test
    void installationDeletedDeveLimparReposPendentesEInstalacaoPreservandoAceita() {
        UUID projeto2 = projeto(usuario, "ARQUIVADO", 20L, "dono/velho");
        UUID pendente = sugestao(usuario, projetoId, "dono/app", 1, 11L, "PENDENTE");
        UUID aceita = sugestao(usuario, projetoId, "dono/app", 2, 12L, "ACEITA");

        String delivery = "d-" + UUID.randomUUID();
        String body = """
                {"action":"deleted","installation":{"id":%d}}
                """.formatted(installationId);

        assertThat(postar(delivery, "installation", body).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_instalacao WHERE usuario_id = ?", Long.class, usuario)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projetoId)).isNull();
        assertThat(jdbc.queryForObject(
                "SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projeto2)).isNull();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_sugestao WHERE id = ?", Long.class, pendente)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT status FROM github_sugestao WHERE id = ?", String.class, aceita)).isEqualTo("ACEITA");
    }

    @Test
    void installationDeletedDesconhecidaDeveSerNoOp() {
        String delivery = "d-" + UUID.randomUUID();
        String body = "{\"action\":\"deleted\",\"installation\":{\"id\":999999}}";

        assertThat(postar(delivery, "installation", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_instalacao WHERE usuario_id = ?", Long.class, usuario)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projetoId)).isEqualTo(10L);
    }

    @Test
    void installationDeletedSemPendentesSoDesligaEApagaInstalacao() {
        sugestao(usuario, projetoId, "dono/app", 3, 13L, "DESCARTADA");
        String delivery = "d-" + UUID.randomUUID();
        String body = """
                {"action":"deleted","installation":{"id":%d}}
                """.formatted(installationId);

        assertThat(postar(delivery, "installation", body).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_instalacao WHERE usuario_id = ?", Long.class, usuario)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projetoId)).isNull();
        assertThat(contarSugestoes(usuario)).isEqualTo(1);
    }

    @Test
    void repositoriesRemovedDeveDesligarSoOsReposIndicados() {
        UUID projetoB = projeto(usuario, "ATIVO", 20L, "dono/site");
        UUID pendenteA = sugestao(usuario, projetoId, "dono/app", 4, 14L, "PENDENTE");
        UUID pendenteB = sugestao(usuario, projetoB, "dono/site", 5, 15L, "PENDENTE");
        UUID aceitaA = sugestao(usuario, projetoId, "dono/app", 6, 16L, "ACEITA");

        String delivery = "d-" + UUID.randomUUID();
        String body = """
                {"action":"removed","installation":{"id":%d},"repositories_removed":[{"id":10,"full_name":"dono/app"}]}
                """.formatted(installationId);

        assertThat(postar(delivery, "installation_repositories", body).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(jdbc.queryForObject(
                "SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projetoId)).isNull();
        assertThat(jdbc.queryForObject(
                "SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projetoB)).isEqualTo(20L);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_sugestao WHERE id = ?", Long.class, pendenteA)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_sugestao WHERE id = ?", Long.class, pendenteB)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT status FROM github_sugestao WHERE id = ?", String.class, aceitaA)).isEqualTo("ACEITA");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_instalacao WHERE usuario_id = ?", Long.class, usuario)).isEqualTo(1);
    }

    @Test
    void repositoriesRemovedDeRepoNaoLigadoDeveSerNoOpParcial() {
        String delivery = "d-" + UUID.randomUUID();
        String body = """
                {"action":"removed","installation":{"id":%d},"repositories_removed":[{"id":999,"full_name":"dono/x"}]}
                """.formatted(installationId);

        assertThat(postar(delivery, "installation_repositories", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(jdbc.queryForObject(
                "SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projetoId)).isEqualTo(10L);
    }

    @Test
    void repositoriesRemovedSemListaDeveSerNoOpDocumentado() {
        String delivery = "d-" + UUID.randomUUID();
        String body = """
                {"action":"removed","installation":{"id":%d}}
                """.formatted(installationId);

        HttpStatusCode status = postar(delivery, "installation_repositories", body).getStatusCode();
        assertThat(status).isEqualTo(NO_CONTENT);
        assertThat(jdbc.queryForObject(
                "SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projetoId)).isEqualTo(10L);
    }

    @Test
    void issuesOpenedDoAppNaoDeveCriarSugestao() {
        String delivery = "d-" + UUID.randomUUID();
        String body = issuesOpened(2002L, 8, "Bot", "x", "dono/app", 10L, Long.parseLong(APP_ID));

        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(contarSugestoes(usuario)).isZero();
    }

    @Test
    void issuesOpenedComRenameDeveAtualizarGithubRepo() {
        String delivery = "d-" + UUID.randomUUID();
        String body = issuesOpened(2003L, 9, "Renomeada", "c", "dono/novo", 10L, null);

        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(jdbc.queryForMap("SELECT github_repo_id, github_repo FROM projeto WHERE id = ?", projetoId))
                .containsEntry("github_repo_id", 10L)
                .containsEntry("github_repo", "dono/novo");
    }

    @Test
    void issuesClosedAssinadoDeveConcluirTarefaVinculada() {
        long issueId = 5100L;
        int numero = 51;
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", numero, issueId, "PENDENTE");
        String delivery = "d-" + UUID.randomUUID();
        String body = issuesClosed(issueId, numero, "dono/app", 10L);

        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(statusTarefa(tarefaId)).isEqualTo("FINALIZADA");
        assertThat(contarDeliveries(delivery)).isEqualTo(1);
        assertThat(contarSugestoes(usuario)).isZero();
        assertThat(contarTarefas(usuario)).isEqualTo(1);
    }

    @Test
    void issuesClosedDeTarefaRecorrenteDeveCriarUmaUnicaSucessoraSemVinculo() {
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 54, 5400L, "PENDENTE");
        jdbc.update("""
                UPDATE tarefa SET prazo = ?, recorrencia = 'SEMANAL', recorrencia_copiar_subtarefas = true,
                       recorrencia_dia_mes = 4
                 WHERE id = ?
                """, Timestamp.from(AGORA.plusSeconds(3 * 86_400)), tarefaId);
        String body = issuesClosed(5400L, 54, "dono/app", 10L);

        assertThat(postar("d-" + UUID.randomUUID(), "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(postar("d-" + UUID.randomUUID(), "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(jdbc.queryForList(
                "SELECT status, github_issue_id FROM tarefa WHERE recorrencia_anterior_id = ?", tarefaId))
                .singleElement()
                .satisfies(s -> assertThat(s)
                        .containsEntry("status", "PENDENTE")
                        .containsEntry("github_issue_id", null));
    }

    @Test
    void redeliveryDeIssuesClosedNaoDeveAlterarDeNovo() {
        long issueId = 5200L;
        int numero = 52;
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", numero, issueId, "PENDENTE");
        String delivery = "d-" + UUID.randomUUID();
        String body = issuesClosed(issueId, numero, "dono/app", 10L);

        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(statusTarefa(tarefaId)).isEqualTo("FINALIZADA");
        Timestamp finalizadaEm = jdbc.queryForObject(
                "SELECT finalizada_em FROM tarefa WHERE id = ?", Timestamp.class, tarefaId);
        Timestamp updatedAt = jdbc.queryForObject(
                "SELECT updated_at FROM tarefa WHERE id = ?", Timestamp.class, tarefaId);

        relogio.agora = AGORA.plusSeconds(120);
        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(statusTarefa(tarefaId)).isEqualTo("FINALIZADA");
        assertThat(jdbc.queryForObject(
                "SELECT finalizada_em FROM tarefa WHERE id = ?", Timestamp.class, tarefaId)).isEqualTo(finalizadaEm);
        assertThat(jdbc.queryForObject(
                "SELECT updated_at FROM tarefa WHERE id = ?", Timestamp.class, tarefaId)).isEqualTo(updatedAt);
        assertThat(contarDeliveries(delivery)).isEqualTo(1);
    }

    @Test
    void issuesClosedSemVinculoDeveSerNoOpCom2xx() {
        UUID tarefaId = tarefaSemVinculo(usuario, projetoId, "PENDENTE");
        String delivery = "d-" + UUID.randomUUID();
        String body = issuesClosed(5300L, 53, "dono/app", 10L);

        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(statusTarefa(tarefaId)).isEqualTo("PENDENTE");
        assertThat(contarTarefas(usuario)).isEqualTo(1);
        assertThat(contarSugestoes(usuario)).isZero();
        assertThat(contarDeliveries(delivery)).isEqualTo(1);
    }

    @Test
    void issuesClosedDeveCreditarEstimativaInteiraEXpUmaVezEmDoisEnvios() {
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 61, 6100L, "PENDENTE");
        String body = issuesClosed(6100L, 61, "dono/app", 10L);

        assertThat(postar("d-" + UUID.randomUUID(), "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        long xpAposPrimeiro = xpEventos(usuario);
        assertThat(postar("d-" + UUID.randomUUID(), "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(statusTarefa(tarefaId)).isEqualTo("FINALIZADA");
        assertThat(minutosConcluidos(tarefaId)).isEqualTo(60);
        assertThat(xpAposPrimeiro).isPositive();
        assertThat(xpEventos(usuario)).isEqualTo(xpAposPrimeiro);
        assertThat(contarExecucoes(tarefaId)).isEqualTo(1);
    }

    @Test
    void issuesClosedComTempoParcialDeveCreditarSoORestante() {
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 62, 6200L, "EM_PROGRESSO");
        execucaoConcluida(usuario, tarefaId, 25);

        assertThat(postar("d-" + UUID.randomUUID(), "issues", issuesClosed(6200L, 62, "dono/app", 10L))
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(statusTarefa(tarefaId)).isEqualTo("FINALIZADA");
        assertThat(minutosConcluidos(tarefaId)).isEqualTo(60);
    }

    @Test
    void issuesClosedDeveLancarNoDiaBrtMesmoComUtcJaVirado() {
        relogio.agora = Instant.parse("2026-12-10T01:30:00Z");
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 63, 6300L, "PENDENTE");

        assertThat(postar("d-" + UUID.randomUUID(), "issues", issuesClosed(6300L, 63, "dono/app", 10L))
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(jdbc.queryForObject("""
                SELECT p.data::text FROM bloco_plano b JOIN plano p ON p.id = b.plano_id
                 WHERE b.tarefa_id = ?
                """, String.class, tarefaId)).isEqualTo("2026-12-09");
    }

    @Test
    void issuesClosedEmTarefaPaiDeveFinalizarSemCreditarTempo() {
        UUID paiId = tarefaVinculada(usuario, projetoId, "dono/app", 64, 6400L, "PENDENTE");
        UUID filhoId = tarefaSemVinculo(usuario, projetoId, "PENDENTE");
        jdbc.update("UPDATE tarefa SET parent_id = ? WHERE id = ?", paiId, filhoId);
        String delivery = "d-" + UUID.randomUUID();

        assertThat(postar(delivery, "issues", issuesClosed(6400L, 64, "dono/app", 10L))
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarDeliveries(delivery)).isEqualTo(1);
        assertThat(statusTarefa(paiId)).isEqualTo("FINALIZADA");
        assertThat(contarExecucoes(paiId)).isZero();
        assertThat(xpEventos(usuario)).isZero();
    }

    @Test
    void issuesClosedSemRestanteDeveFinalizarSemNovoTempo() {
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 65, 6500L, "EM_PROGRESSO");
        execucaoConcluida(usuario, tarefaId, 60);

        assertThat(postar("d-" + UUID.randomUUID(), "issues", issuesClosed(6500L, 65, "dono/app", 10L))
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(statusTarefa(tarefaId)).isEqualTo("FINALIZADA");
        assertThat(contarExecucoes(tarefaId)).isEqualTo(1);
        assertThat(minutosConcluidos(tarefaId)).isEqualTo(60);
    }

    @Test
    void issuesClosedDeSubtarefaDeveCreditarTempoEFinalizarOPai() {
        UUID paiId = tarefaSemVinculo(usuario, projetoId, "PENDENTE");
        UUID filhaId = tarefaVinculada(usuario, projetoId, "dono/app", 66, 6600L, "PENDENTE");
        jdbc.update("UPDATE tarefa SET parent_id = ? WHERE id = ?", paiId, filhaId);

        assertThat(postar("d-" + UUID.randomUUID(), "issues", issuesClosed(6600L, 66, "dono/app", 10L))
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(statusTarefa(filhaId)).isEqualTo("FINALIZADA");
        assertThat(minutosConcluidos(filhaId)).isEqualTo(60);
        assertThat(statusTarefa(paiId)).isEqualTo("FINALIZADA");
        assertThat(contarExecucoes(paiId)).isZero();
    }

    @Test
    void issuesClosedAposConclusaoManualNaoDeveDuplicarTempoNemXp() {
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 67, 6700L, "PENDENTE");
        tarefaExecucaoAvulsaService.concluirDireto(usuario, tarefaId, 60, null, null);
        long xpAntes = xpEventos(usuario);
        assertThat(xpAntes).isEqualTo(2); // execução + tarefa finalizada
        assertThat(statusTarefa(tarefaId)).isEqualTo("FINALIZADA");
        String delivery = "d-" + UUID.randomUUID();

        assertThat(postar(delivery, "issues", issuesClosed(6700L, 67, "dono/app", 10L))
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarDeliveries(delivery)).isEqualTo(1);
        assertThat(statusTarefa(tarefaId)).isEqualTo("FINALIZADA");
        assertThat(contarExecucoes(tarefaId)).isEqualTo(1);
        assertThat(minutosConcluidos(tarefaId)).isEqualTo(60);
        assertThat(xpEventos(usuario)).isEqualTo(xpAntes);
    }

    @Test
    void issuesClosedComTempoJaCompletoMasTarefaAbertaDeveFinalizarSemNovoTempoNemXp() {
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 71, 7100L, "PENDENTE");
        tarefaExecucaoAvulsaService.concluirDireto(usuario, tarefaId, 60, null, null);
        // tarefa reaberta: 60 min creditados, mas ainda não FINALIZADA quando o webhook chega
        jdbc.update("UPDATE tarefa SET status = 'EM_PROGRESSO' WHERE id = ?", tarefaId);
        long xpAntes = xpEventos(usuario);
        assertThat(xpAntes).isEqualTo(2); // execução + tarefa finalizada
        String delivery = "d-" + UUID.randomUUID();

        assertThat(postar(delivery, "issues", issuesClosed(7100L, 71, "dono/app", 10L))
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarDeliveries(delivery)).isEqualTo(1);
        assertThat(statusTarefa(tarefaId)).isEqualTo("FINALIZADA");
        assertThat(contarExecucoes(tarefaId)).isEqualTo(1);
        assertThat(minutosConcluidos(tarefaId)).isEqualTo(60);
        assertThat(xpEventos(usuario)).isEqualTo(xpAntes);
    }

    @Test
    void issuesClosedDeTarefaBloqueadaPorEsperaDeveGravarDeliverySemMudarEstado() {
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 68, 6800L, "PENDENTE");
        UUID alvoId = tarefaSemVinculo(usuario, projetoId, "PENDENTE");
        jdbc.update("""
                INSERT INTO espera (id, usuario_id, origem_tipo, origem_id, alvo_tipo, alvo_id, created_at)
                VALUES (?, ?, 'TAREFA', ?, 'TAREFA', ?, ?)
                """, UUID.randomUUID(), usuario, tarefaId, alvoId, Timestamp.from(CRIADO));
        String delivery = "d-" + UUID.randomUUID();

        assertThat(postar(delivery, "issues", issuesClosed(6800L, 68, "dono/app", 10L))
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarDeliveries(delivery)).isEqualTo(1);
        assertThat(statusTarefa(tarefaId)).isEqualTo("PENDENTE");
        assertThat(contarExecucoes(tarefaId)).isZero();
        assertThat(xpEventos(usuario)).isZero();
    }

    @Test
    void issuesClosedDeTarefaCanceladaNaoDeveReabrirNemCreditarTempo() {
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 69, 6900L, "CANCELADA");
        String delivery = "d-" + UUID.randomUUID();

        assertThat(postar(delivery, "issues", issuesClosed(6900L, 69, "dono/app", 10L))
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarDeliveries(delivery)).isEqualTo(1);
        assertThat(statusTarefa(tarefaId)).isEqualTo("CANCELADA");
        assertThat(contarExecucoes(tarefaId)).isZero();
        assertThat(xpEventos(usuario)).isZero();
    }

    @Test
    void issuesClosedComMesmoDeliveryNaoDeveCreditarTempoNemXpDeNovo() {
        UUID tarefaId = tarefaVinculada(usuario, projetoId, "dono/app", 70, 7000L, "PENDENTE");
        String delivery = "d-" + UUID.randomUUID();
        String body = issuesClosed(7000L, 70, "dono/app", 10L);

        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);
        long xp = xpEventos(usuario);
        assertThat(postar(delivery, "issues", body).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(contarDeliveries(delivery)).isEqualTo(1);
        assertThat(minutosConcluidos(tarefaId)).isEqualTo(60);
        assertThat(contarExecucoes(tarefaId)).isEqualTo(1);
        assertThat(xp).isPositive();
        assertThat(xpEventos(usuario)).isEqualTo(xp);
    }

    private void execucaoConcluida(UUID usuarioId, UUID tarefaId, int minutos) {
        Timestamp ts = Timestamp.from(CRIADO);
        UUID planoId = UUID.randomUUID();
        UUID blocoId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO plano (id, usuario_id, data, versao, status, tem_conflito, gerado_em, created_at, updated_at)
                VALUES (?, ?, DATE '2026-11-30', 1, 'TAREFA_AVULSA', false, ?, ?, ?)
                """, planoId, usuarioId, ts, ts, ts);
        jdbc.update("""
                INSERT INTO bloco_plano (id, plano_id, tarefa_id, duracao_minutos, ordem, created_at, updated_at)
                VALUES (?, ?, ?, ?, 1, ?, ?)
                """, blocoId, planoId, tarefaId, minutos, ts, ts);
        jdbc.update("""
                INSERT INTO execucao (id, usuario_id, bloco_plano_id, status, concluido_em, created_at, updated_at)
                VALUES (?, ?, ?, 'CONCLUIDO', ?, ?, ?)
                """, UUID.randomUUID(), usuarioId, blocoId, ts, ts, ts);
    }

    private long minutosConcluidos(UUID tarefaId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(b.duracao_minutos), 0) FROM execucao e
                  JOIN bloco_plano b ON b.id = e.bloco_plano_id
                 WHERE b.tarefa_id = ? AND e.status = 'CONCLUIDO'
                """, Long.class, tarefaId);
    }

    private long contarExecucoes(UUID tarefaId) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM execucao e JOIN bloco_plano b ON b.id = e.bloco_plano_id
                 WHERE b.tarefa_id = ?
                """, Long.class, tarefaId);
    }

    private long xpEventos(UUID usuarioId) {
        return jdbc.queryForObject("SELECT count(*) FROM xp_evento WHERE usuario_id = ?", Long.class, usuarioId);
    }

    private ResponseEntity<Void> postar(String delivery, String evento, String body) {
        byte[] corpo = body.getBytes(StandardCharsets.UTF_8);
        String assinatura = GithubWebhookAssinatura.assinar(corpo, SECRET);
        return restTemplate.postForEntity(
                "/integracoes/github/webhook",
                new HttpEntity<>(corpo, headers(delivery, evento, assinatura)),
                Void.class);
    }

    private static HttpHeaders headers(String delivery, String evento, String assinatura) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Hub-Signature-256", assinatura);
        headers.set("X-GitHub-Delivery", delivery);
        headers.set("X-GitHub-Event", evento);
        return headers;
    }

    private UUID projeto(UUID usuarioId, String status, Long repoId, String repo) {
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(CRIADO);
        jdbc.update("""
                INSERT INTO projeto (id, usuario_id, nome, status, created_at, updated_at, github_repo_id, github_repo)
                VALUES (?, ?, 'P', ?, ?, ?, ?, ?)
                """, id, usuarioId, status, ts, ts, repoId, repo);
        return id;
    }

    private UUID sugestao(
            UUID usuarioId, UUID projeto, String repo, int numero, long issueId, String status
    ) {
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(CRIADO);
        jdbc.update("""
                INSERT INTO github_sugestao
                  (id, usuario_id, projeto_id, github_repo, github_issue_numero, github_issue_id,
                   titulo, corpo, url, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 't', 'c', 'https://github.com/x/y/issues/1', ?, ?, ?)
                """, id, usuarioId, projeto, repo, numero, issueId, status, ts, ts);
        return id;
    }

    private String issuesOpened(
            long issueId, int numero, String titulo, String corpo, String fullName, long repoId, Long viaApp
    ) {
        return issuesOpenedComInstallation(installationId, issueId, numero, titulo, corpo, fullName, repoId, viaApp);
    }

    private String issuesClosed(long issueId, int numero, String fullName, long repoId) {
        return """
                {
                  "action":"closed",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"%s"},
                  "issue":{
                    "id":%d,
                    "number":%d,
                    "title":"Fechada",
                    "body":"ok",
                    "html_url":"https://github.com/%s/issues/%d",
                    "state":"closed"
                  }
                }
                """.formatted(installationId, repoId, fullName, issueId, numero, fullName, numero);
    }

    private static String issuesOpenedComInstallation(
            long installation,
            long issueId,
            int numero,
            String titulo,
            String corpo,
            String fullName,
            long repoId,
            Long viaApp
    ) {
        String via = viaApp == null ? "" : ",\"performed_via_github_app\":{\"id\":%d}".formatted(viaApp);
        return """
                {
                  "action":"opened",
                  "installation":{"id":%d},
                  "repository":{"id":%d,"full_name":"%s"},
                  "issue":{
                    "id":%d,
                    "number":%d,
                    "title":"%s",
                    "body":"%s",
                    "html_url":"https://github.com/%s/issues/%d"%s
                  }
                }
                """.formatted(installation, repoId, fullName, issueId, numero, titulo, corpo, fullName, numero, via);
    }

    private UUID tarefaVinculada(
            UUID usuarioId, UUID projeto, String repo, int numero, long issueId, String status
    ) {
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(CRIADO);
        String url = "https://github.com/%s/issues/%d".formatted(repo, numero);
        jdbc.update("""
                INSERT INTO tarefa
                  (id, usuario_id, titulo, descricao, prioridade, status, duracao_minutos,
                   projeto_id, created_at, updated_at, deleted_at,
                   github_repo, github_issue_numero, github_issue_url, github_issue_id)
                VALUES (?, ?, 'Vinculada', '', 'MEDIA', ?, 60, ?, ?, ?, NULL, ?, ?, ?, ?)
                """, id, usuarioId, status, projeto, ts, ts, repo, numero, url, issueId);
        return id;
    }

    private UUID tarefaSemVinculo(UUID usuarioId, UUID projeto, String status) {
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(CRIADO);
        jdbc.update("""
                INSERT INTO tarefa
                  (id, usuario_id, titulo, descricao, prioridade, status, duracao_minutos,
                   projeto_id, created_at, updated_at, deleted_at)
                VALUES (?, ?, 'Sem vínculo', '', 'MEDIA', ?, 60, ?, ?, ?, NULL)
                """, id, usuarioId, status, projeto, ts, ts);
        return id;
    }

    private String statusTarefa(UUID tarefaId) {
        return jdbc.queryForObject("SELECT status FROM tarefa WHERE id = ?", String.class, tarefaId);
    }

    private long contarSugestoes(UUID usuarioId) {
        return jdbc.queryForObject("SELECT count(*) FROM github_sugestao WHERE usuario_id = ?", Long.class, usuarioId);
    }

    private long contarTarefas(UUID usuarioId) {
        return jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE usuario_id = ?", Long.class, usuarioId);
    }

    private long contarDeliveries(String delivery) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM github_webhook_delivery WHERE delivery_id = ?", Long.class, delivery);
    }
}
