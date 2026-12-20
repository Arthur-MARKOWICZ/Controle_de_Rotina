package com.controlerotina.projeto;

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

/** Migra até a V38, semeia dados antigos e sobe para a V39 (opções de sincronização automática com o GitHub). */
@Testcontainers
class ProjetoGithubSyncMigrationIT {

    private static final Instant CRIADO = Instant.parse("2026-11-01T12:00:00Z");

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static final UUID USUARIO_ANTIGO = UUID.randomUUID();
    private static final UUID PROJETO_ANTIGO = UUID.randomUUID();
    private static final UUID TAREFA_ANTIGA = UUID.randomUUID();

    @BeforeAll
    static void migrarSemearEMigrar() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);

        Flyway.configure().dataSource(dataSource).target("38").load().migrate();
        semearUsuario(USUARIO_ANTIGO);
        semearProjeto(PROJETO_ANTIGO, USUARIO_ANTIGO);
        jdbc.update("INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, status, duracao_minutos, created_at, updated_at)"
                        + " VALUES (?, ?, 'T', '', 'MEDIA', 'PENDENTE', 30, ?, ?)",
                TAREFA_ANTIGA, USUARIO_ANTIGO, Timestamp.from(CRIADO), Timestamp.from(CRIADO));

        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @Test
    void deveDeixarProjetosEExistentesComAsOpcoesDesligadas() {
        assertThat(opcoes(PROJETO_ANTIGO))
                .containsEntry("github_criar_tarefa_auto", false)
                .containsEntry("github_criar_issue_auto", false);
    }

    @Test
    void deveDeixarTarefasExistentesSemCodigoDeFalha() {
        assertThat(jdbc.queryForObject(
                "SELECT github_issue_auto_erro FROM tarefa WHERE id = ?", String.class, TAREFA_ANTIGA)).isNull();
    }

    @Test
    void deveAceitarAsOpcoesLigadasComRepoLigado() {
        UUID projeto = novoProjeto();
        ligar(projeto, 10L, "dono/app");

        jdbc.update("UPDATE projeto SET github_criar_tarefa_auto = TRUE, github_criar_issue_auto = TRUE WHERE id = ?", projeto);

        assertThat(opcoes(projeto))
                .containsEntry("github_criar_tarefa_auto", true)
                .containsEntry("github_criar_issue_auto", true);
    }

    @Test
    void deveRecusarTarefaAutoLigadaSemRepo() {
        UUID projeto = novoProjeto();

        assertThatThrownBy(() -> jdbc.update("UPDATE projeto SET github_criar_tarefa_auto = TRUE WHERE id = ?", projeto))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_projeto_github_sync_auto");
        assertThat(opcoes(projeto)).containsEntry("github_criar_tarefa_auto", false);
    }

    @Test
    void deveRecusarIssueAutoLigadaSemRepo() {
        UUID projeto = novoProjeto();

        assertThatThrownBy(() -> jdbc.update("UPDATE projeto SET github_criar_issue_auto = TRUE WHERE id = ?", projeto))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_projeto_github_sync_auto");
        assertThat(opcoes(projeto)).containsEntry("github_criar_issue_auto", false);
    }

    @Test
    void deveRecusarDesligarORepoSemZerarAsOpcoes() {
        UUID projeto = novoProjeto();
        ligar(projeto, 11L, "dono/site");
        jdbc.update("UPDATE projeto SET github_criar_issue_auto = TRUE WHERE id = ?", projeto);

        assertThatThrownBy(() -> jdbc.update("UPDATE projeto SET github_repo_id = NULL, github_repo = NULL WHERE id = ?", projeto))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_projeto_github_sync_auto");
        assertThat(jdbc.queryForObject("SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projeto)).isEqualTo(11L);
    }

    @Test
    void deveAceitarDesligarORepoJuntoComAsOpcoes() {
        UUID projeto = novoProjeto();
        ligar(projeto, 12L, "dono/x");
        jdbc.update("UPDATE projeto SET github_criar_tarefa_auto = TRUE WHERE id = ?", projeto);

        jdbc.update("UPDATE projeto SET github_repo_id = NULL, github_repo = NULL, github_criar_tarefa_auto = FALSE WHERE id = ?", projeto);

        assertThat(opcoes(projeto)).containsEntry("github_criar_tarefa_auto", false);
    }

    @Test
    void deveRecusarOpcaoNula() {
        UUID projeto = novoProjeto();

        assertThatThrownBy(() -> jdbc.update("UPDATE projeto SET github_criar_issue_auto = NULL WHERE id = ?", projeto))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static Map<String, Object> opcoes(UUID projeto) {
        return jdbc.queryForMap(
                "SELECT github_criar_tarefa_auto, github_criar_issue_auto FROM projeto WHERE id = ?", projeto);
    }

    private static UUID novoProjeto() {
        UUID id = UUID.randomUUID();
        UUID usuario = UUID.randomUUID();
        semearUsuario(usuario);
        semearProjeto(id, usuario);
        return id;
    }

    private static void ligar(UUID projeto, long repoId, String repo) {
        jdbc.update("UPDATE projeto SET github_repo_id = ?, github_repo = ? WHERE id = ?", repoId, repo, projeto);
    }

    private static void semearUsuario(UUID id) {
        jdbc.update("INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at) VALUES (?, ?, 'x', 'U', ?, ?)",
                id, "sync-" + id + "@email.com", Timestamp.from(CRIADO), Timestamp.from(CRIADO));
    }

    private static void semearProjeto(UUID id, UUID usuario) {
        Timestamp ts = Timestamp.from(CRIADO);
        jdbc.update("INSERT INTO projeto (id, usuario_id, nome, status, created_at, updated_at) VALUES (?, ?, 'P', 'ATIVO', ?, ?)",
                id, usuario, ts, ts);
    }
}
