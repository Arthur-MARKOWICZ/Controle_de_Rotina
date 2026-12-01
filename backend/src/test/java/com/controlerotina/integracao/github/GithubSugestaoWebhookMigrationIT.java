package com.controlerotina.integracao.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Migra até a V32, semeia uma tarefa como estava antes e sobe para a V33, para provar
 * {@code github_issue_id}, as tabelas de delivery/sugestão e as constraints do design D3/D6/D8.
 */
@Testcontainers
class GithubSugestaoWebhookMigrationIT {

    private static final Instant CRIADA = Instant.parse("2026-11-01T12:00:00Z");
    private static final String URL = "https://github.com/dono/repo/issues/12";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static final UUID USUARIO_ANTIGO = UUID.randomUUID();
    private static final UUID TAREFA_ANTIGA = UUID.randomUUID();

    @BeforeAll
    static void migrarSemearEMigrar() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);

        Flyway.configure().dataSource(dataSource).target("32").load().migrate();
        semearUsuario(USUARIO_ANTIGO);
        semearTarefa(TAREFA_ANTIGA, USUARIO_ANTIGO);

        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @Test
    void deveDeixarTarefasExistentesSemVinculoComIssueIdNulo() {
        Map<String, Object> linha = jdbc.queryForMap(
                "SELECT github_repo, github_issue_numero, github_issue_url, github_issue_id FROM tarefa WHERE id = ?",
                TAREFA_ANTIGA);

        assertThat(linha.values()).containsOnlyNulls();
    }

    @Test
    void deveGravarVinculoCompletoComOsQuatroCampos() {
        UUID tarefa = novaTarefa(novoUsuario());

        vincular(tarefa, "dono/repo", 12, URL, 999L);

        Map<String, Object> linha = jdbc.queryForMap(
                "SELECT github_repo, github_issue_numero, github_issue_url, github_issue_id FROM tarefa WHERE id = ?",
                tarefa);
        assertThat(linha)
                .containsEntry("github_repo", "dono/repo")
                .containsEntry("github_issue_numero", 12)
                .containsEntry("github_issue_url", URL)
                .containsEntry("github_issue_id", 999L);
    }

    @Test
    void deveRecusarVinculoParcialSemIssueId() {
        UUID tarefa = novaTarefa(novoUsuario());

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE tarefa SET github_repo = ?, github_issue_numero = ?, github_issue_url = ? WHERE id = ?",
                "dono/repo", 12, URL, tarefa))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_tarefa_github_completo");
        assertThat(issueIdDe(tarefa)).isNull();
    }

    @Test
    void deveRecusarDoisVinculosComMesmoIssueIdNoMesmoUsuario() {
        UUID usuario = novoUsuario();
        UUID primeira = novaTarefa(usuario);
        UUID segunda = novaTarefa(usuario);
        vincular(primeira, "dono/repo", 12, URL, 555L);

        assertThatThrownBy(() -> vincular(segunda, "dono/outro", 99, "https://github.com/dono/outro/issues/99", 555L))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_tarefa_github_issue_id");
        assertThat(issueIdDe(segunda)).isNull();
    }

    @Test
    void deveRecusarDeliveryComPkDuplicada() {
        Instant agora = Instant.parse("2026-12-01T12:00:00Z");
        jdbc.update("INSERT INTO github_webhook_delivery (delivery_id, recebido_em) VALUES (?, ?)",
                "abc-delivery", Timestamp.from(agora));

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO github_webhook_delivery (delivery_id, recebido_em) VALUES (?, ?)",
                "abc-delivery", Timestamp.from(agora)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_webhook_delivery WHERE delivery_id = ?", Integer.class, "abc-delivery"))
                .isEqualTo(1);
    }

    @Test
    void deveRecusarSugestaoDuplicadaPorUsuarioEIssueId() {
        UUID usuario = novoUsuario();
        UUID projeto = novoProjeto(usuario);
        UUID primeira = UUID.randomUUID();
        UUID segunda = UUID.randomUUID();
        inserirSugestao(primeira, usuario, projeto, 777L);

        assertThatThrownBy(() -> inserirSugestao(segunda, usuario, projeto, 777L))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_github_sugestao_issue");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_sugestao WHERE usuario_id = ? AND github_issue_id = 777",
                Integer.class, usuario)).isEqualTo(1);
    }

    private static UUID novoUsuario() {
        UUID id = UUID.randomUUID();
        semearUsuario(id);
        return id;
    }

    private static UUID novaTarefa(UUID usuario) {
        UUID id = UUID.randomUUID();
        semearTarefa(id, usuario);
        return id;
    }

    private static UUID novoProjeto(UUID usuario) {
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(CRIADA);
        jdbc.update("INSERT INTO projeto (id, usuario_id, nome, status, created_at, updated_at) VALUES (?, ?, 'P', 'ATIVO', ?, ?)",
                id, usuario, ts, ts);
        return id;
    }

    private static void vincular(UUID tarefa, String repo, int numero, String url, long issueId) {
        jdbc.update("""
                UPDATE tarefa
                   SET github_repo = ?, github_issue_numero = ?, github_issue_url = ?, github_issue_id = ?
                 WHERE id = ?
                """, repo, numero, url, issueId, tarefa);
    }

    private static Long issueIdDe(UUID tarefa) {
        return jdbc.queryForObject("SELECT github_issue_id FROM tarefa WHERE id = ?", Long.class, tarefa);
    }

    private static void inserirSugestao(UUID id, UUID usuario, UUID projeto, long issueId) {
        Timestamp ts = Timestamp.from(CRIADA);
        jdbc.update("""
                INSERT INTO github_sugestao (
                    id, usuario_id, projeto_id, github_repo, github_issue_numero, github_issue_id,
                    titulo, corpo, url, status, created_at, updated_at)
                VALUES (?, ?, ?, 'dono/repo', 12, ?, 'T', '(sem descrição)', ?, 'PENDENTE', ?, ?)
                """, id, usuario, projeto, issueId, URL, ts, ts);
    }

    private static void semearUsuario(UUID id) {
        jdbc.update("INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at) VALUES (?, ?, 'x', 'U', ?, ?)",
                id, "gh-" + id + "@email.com", Timestamp.from(CRIADA), Timestamp.from(CRIADA));
    }

    private static void semearTarefa(UUID id, UUID usuario) {
        Timestamp ts = Timestamp.from(CRIADA);
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, prazo, status, duracao_minutos, created_at, updated_at, deleted_at)
                VALUES (?, ?, 'T', '', 'MEDIA', NULL, 'PENDENTE', 60, ?, ?, NULL)
                """, id, usuario, ts, ts);
    }
}
