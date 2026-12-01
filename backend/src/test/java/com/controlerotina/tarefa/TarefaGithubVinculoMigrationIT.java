package com.controlerotina.tarefa;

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
 * Migra até a V29, semeia uma tarefa como estava antes e sobe para a V30, para provar as colunas
 * e as constraints de vínculo com issue do GitHub direto no banco.
 */
@Testcontainers
class TarefaGithubVinculoMigrationIT {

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

        Flyway.configure().dataSource(dataSource).target("29").load().migrate();
        semearUsuario(USUARIO_ANTIGO);
        semearTarefa(TAREFA_ANTIGA, USUARIO_ANTIGO, null);

        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @Test
    void deveDeixarTarefasExistentesSemVinculo() {
        Map<String, Object> linha = jdbc.queryForMap(
                "SELECT github_repo, github_issue_numero, github_issue_url FROM tarefa WHERE id = ?", TAREFA_ANTIGA);

        assertThat(linha.values()).containsOnlyNulls();
    }

    @Test
    void deveAceitarMesmoVinculoParaOutroUsuario() {
        UUID a = novoUsuario();
        UUID b = novoUsuario();
        vincular(novaTarefa(a), "dono/repo", 12, URL);

        vincular(novaTarefa(b), "dono/repo", 12, URL);

        assertThat(contarVinculos("dono/repo", 12)).isEqualTo(2);
    }

    @Test
    void deveAceitarMesmoNumeroEmOutroRepo() {
        UUID a = novoUsuario();
        vincular(novaTarefa(a), "dono/repo", 12, URL);

        vincular(novaTarefa(a), "dono/outro", 12, "https://github.com/dono/outro/issues/12");

        assertThat(jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE usuario_id = ? AND github_issue_numero = 12",
                Integer.class, a)).isEqualTo(2);
    }

    @Test
    void devePermitirVariasTarefasSemVinculoDoMesmoUsuario() {
        UUID a = novoUsuario();
        novaTarefa(a);
        novaTarefa(a);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE usuario_id = ? AND github_repo IS NULL",
                Integer.class, a)).isEqualTo(2);
    }

    @Test
    void deveRecusarVinculoDuplicadoMesmoComTarefaApagada() {
        UUID a = novoUsuario();
        UUID apagada = novaTarefa(a);
        vincular(apagada, "dono/repo", 12, URL);
        jdbc.update("UPDATE tarefa SET deleted_at = ? WHERE id = ?", Timestamp.from(CRIADA), apagada);
        UUID segunda = novaTarefa(a);

        assertThatThrownBy(() -> vincular(segunda, "dono/repo", 12, URL))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_tarefa_github_issue");
        assertThat(repoDe(segunda)).isNull();
    }

    @Test
    void deveRecusarVinculoParcial() {
        UUID tarefa = novaTarefa(novoUsuario());

        assertThatThrownBy(() -> jdbc.update("UPDATE tarefa SET github_repo = 'dono/repo' WHERE id = ?", tarefa))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_tarefa_github_completo");
        assertThat(repoDe(tarefa)).isNull();
    }

    @Test
    void deveRecusarNumeroZero() {
        UUID tarefa = novaTarefa(novoUsuario());

        assertThatThrownBy(() -> vincular(tarefa, "dono/repo", 0, URL))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_tarefa_github_numero");
    }

    @Test
    void deveRecusarRepoEmMaiusculasOuSemBarra() {
        UUID tarefa = novaTarefa(novoUsuario());

        assertThatThrownBy(() -> vincular(tarefa, "Dono/Repo", 12, URL))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_tarefa_github_repo");
        assertThatThrownBy(() -> vincular(tarefa, "dono", 12, URL))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_tarefa_github_repo");
        assertThat(repoDe(tarefa)).isNull();
    }

    private static UUID novoUsuario() {
        UUID id = UUID.randomUUID();
        semearUsuario(id);
        return id;
    }

    private static UUID novaTarefa(UUID usuario) {
        UUID id = UUID.randomUUID();
        semearTarefa(id, usuario, null);
        return id;
    }

    private static void vincular(UUID tarefa, String repo, int numero, String url) {
        // V33 exige os quatro campos juntos; o id é só para satisfazer o CHECK nestes cenários de (repo, número).
        long issueId = Math.abs((long) repo.hashCode()) * 1_000_000L + numero;
        jdbc.update("""
                UPDATE tarefa
                   SET github_repo = ?, github_issue_numero = ?, github_issue_url = ?, github_issue_id = ?
                 WHERE id = ?
                """, repo, numero, url, issueId, tarefa);
    }

    private static String repoDe(UUID tarefa) {
        return jdbc.queryForObject("SELECT github_repo FROM tarefa WHERE id = ?", String.class, tarefa);
    }

    private static int contarVinculos(String repo, int numero) {
        return jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE github_repo = ? AND github_issue_numero = ?",
                Integer.class, repo, numero);
    }

    private static void semearUsuario(UUID id) {
        jdbc.update("INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at) VALUES (?, ?, 'x', 'U', ?, ?)",
                id, "gh-" + id + "@email.com", Timestamp.from(CRIADA), Timestamp.from(CRIADA));
    }

    private static void semearTarefa(UUID id, UUID usuario, Instant deletedAt) {
        Timestamp ts = Timestamp.from(CRIADA);
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, prazo, status, duracao_minutos, created_at, updated_at, deleted_at)
                VALUES (?, ?, 'T', '', 'MEDIA', NULL, 'PENDENTE', 60, ?, ?, ?)
                """, id, usuario, ts, ts, deletedAt == null ? null : Timestamp.from(deletedAt));
    }
}
