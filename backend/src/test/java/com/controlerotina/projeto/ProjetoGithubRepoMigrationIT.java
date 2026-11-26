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

/**
 * Migra até a V31, semeia um projeto como estava antes e sobe para a V32, para provar as colunas
 * e as constraints de vínculo projeto ↔ repositório do GitHub direto no banco.
 */
@Testcontainers
class ProjetoGithubRepoMigrationIT {

    private static final Instant CRIADO = Instant.parse("2026-11-01T12:00:00Z");

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static final UUID USUARIO_ANTIGO = UUID.randomUUID();
    private static final UUID PROJETO_ANTIGO = UUID.randomUUID();

    @BeforeAll
    static void migrarSemearEMigrar() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);

        Flyway.configure().dataSource(dataSource).target("31").load().migrate();
        semearUsuario(USUARIO_ANTIGO);
        semearProjeto(PROJETO_ANTIGO, USUARIO_ANTIGO, "ATIVO");

        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @Test
    void deveDeixarProjetosExistentesSemRepo() {
        Map<String, Object> linha = jdbc.queryForMap(
                "SELECT github_repo_id, github_repo FROM projeto WHERE id = ?", PROJETO_ANTIGO);

        assertThat(linha.values()).containsOnlyNulls();
    }

    @Test
    void deveAceitarMesmoRepoParaOutroUsuario() {
        UUID a = novoProjeto(novoUsuario(), "ATIVO");
        UUID b = novoProjeto(novoUsuario(), "ATIVO");
        ligar(a, 10L, "dono/app");

        ligar(b, 10L, "dono/app");

        assertThat(jdbc.queryForObject("SELECT count(*) FROM projeto WHERE github_repo_id = 10", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void devePermitirVariosProjetosSemRepoDoMesmoUsuario() {
        UUID usuario = novoUsuario();
        novoProjeto(usuario, "ATIVO");
        novoProjeto(usuario, "ARQUIVADO");

        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM projeto WHERE usuario_id = ? AND github_repo_id IS NULL", Integer.class, usuario))
                .isEqualTo(2);
    }

    @Test
    void deveApagarProjetoComRepoAoExcluirUsuario() {
        UUID usuario = novoUsuario();
        UUID projeto = novoProjeto(usuario, "ATIVO");
        ligar(projeto, 77L, "dono/apagado");

        jdbc.update("DELETE FROM usuario WHERE id = ?", usuario);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM projeto WHERE id = ?", Integer.class, projeto))
                .isZero();
    }

    @Test
    void deveRecusarMesmoRepoEmDoisProjetosDoUsuarioMesmoArquivado() {
        UUID usuario = novoUsuario();
        UUID arquivado = novoProjeto(usuario, "ARQUIVADO");
        ligar(arquivado, 20L, "dono/app");
        UUID outro = novoProjeto(usuario, "ATIVO");

        assertThatThrownBy(() -> ligar(outro, 20L, "dono/app"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_projeto_github_repo");
        assertThat(repoIdDe(outro)).isNull();
    }

    @Test
    void deveRecusarVinculoParcial() {
        UUID projeto = novoProjeto(novoUsuario(), "ATIVO");

        assertThatThrownBy(() -> jdbc.update("UPDATE projeto SET github_repo_id = 30 WHERE id = ?", projeto))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_projeto_github_completo");
        assertThatThrownBy(() -> jdbc.update("UPDATE projeto SET github_repo = 'dono/app' WHERE id = ?", projeto))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_projeto_github_completo");
        assertThat(repoIdDe(projeto)).isNull();
    }

    @Test
    void deveRecusarIdZero() {
        UUID projeto = novoProjeto(novoUsuario(), "ATIVO");

        assertThatThrownBy(() -> ligar(projeto, 0L, "dono/app"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_projeto_github_repo_id");
    }

    @Test
    void deveRecusarNomeEmMaiusculasOuSemBarra() {
        UUID projeto = novoProjeto(novoUsuario(), "ATIVO");

        assertThatThrownBy(() -> ligar(projeto, 40L, "Dono/App"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_projeto_github_repo");
        assertThatThrownBy(() -> ligar(projeto, 40L, "dono"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_projeto_github_repo");
        assertThat(repoIdDe(projeto)).isNull();
    }

    private static UUID novoUsuario() {
        UUID id = UUID.randomUUID();
        semearUsuario(id);
        return id;
    }

    private static UUID novoProjeto(UUID usuario, String status) {
        UUID id = UUID.randomUUID();
        semearProjeto(id, usuario, status);
        return id;
    }

    private static void ligar(UUID projeto, long repoId, String repo) {
        jdbc.update("UPDATE projeto SET github_repo_id = ?, github_repo = ? WHERE id = ?", repoId, repo, projeto);
    }

    private static Long repoIdDe(UUID projeto) {
        return jdbc.queryForObject("SELECT github_repo_id FROM projeto WHERE id = ?", Long.class, projeto);
    }

    private static void semearUsuario(UUID id) {
        jdbc.update("INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at) VALUES (?, ?, 'x', 'U', ?, ?)",
                id, "gh-" + id + "@email.com", Timestamp.from(CRIADO), Timestamp.from(CRIADO));
    }

    private static void semearProjeto(UUID id, UUID usuario, String status) {
        Timestamp ts = Timestamp.from(CRIADO);
        jdbc.update("INSERT INTO projeto (id, usuario_id, nome, status, created_at, updated_at) VALUES (?, ?, 'P', ?, ?, ?)",
                id, usuario, status, ts, ts);
    }
}
