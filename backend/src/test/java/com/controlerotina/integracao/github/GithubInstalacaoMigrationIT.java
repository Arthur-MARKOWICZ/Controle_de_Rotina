package com.controlerotina.integracao.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/** Constraints da V31 direto no banco: unicidade nos dois sentidos e cascata da conta. */
@Testcontainers
class GithubInstalacaoMigrationIT {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcTemplate jdbc;

    @BeforeAll
    static void migrar() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @Test
    void deveGravarVinculo() {
        UUID usuario = usuario();

        inserir(usuario, 1001L, "fulano");

        assertThat(jdbc.queryForObject(
                "SELECT conta FROM github_instalacao WHERE usuario_id = ?", String.class, usuario)).isEqualTo("fulano");
    }

    @Test
    void doisUsuariosComInstalacoesDiferentesDevemConviver() {
        inserir(usuario(), 2001L, "a");
        inserir(usuario(), 2002L, "b");

        assertThat(contar("installation_id IN (2001, 2002)")).isEqualTo(2);
    }

    @Test
    void apagarUsuarioDeveApagarVinculo() {
        UUID usuario = usuario();
        inserir(usuario, 3001L, "fulano");

        jdbc.update("DELETE FROM usuario WHERE id = ?", usuario);

        assertThat(contar("installation_id = 3001")).isZero();
    }

    @Test
    void usuarioSemVinculoNaoDeveSerAfetadoPelaCascataDeOutro() {
        UUID comVinculo = usuario();
        UUID semVinculo = usuario();
        inserir(comVinculo, 4001L, "fulano");

        jdbc.update("DELETE FROM usuario WHERE id = ?", comVinculo);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuario WHERE id = ?", Long.class, semVinculo)).isEqualTo(1);
    }

    @Test
    void mesmaInstalacaoParaOutroUsuarioDeveViolarUnicidade() {
        inserir(usuario(), 5001L, "a");
        UUID outro = usuario();

        assertThatThrownBy(() -> inserir(outro, 5001L, "b"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_github_instalacao_installation");
        assertThat(contar("usuario_id = '" + outro + "'")).isZero();
    }

    @Test
    void segundaInstalacaoDoMesmoUsuarioDeveViolarUnicidade() {
        UUID usuario = usuario();
        inserir(usuario, 6001L, "a");

        assertThatThrownBy(() -> inserir(usuario, 6002L, "a"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_github_instalacao_usuario");
    }

    @Test
    void contaNulaDeveSerRecusada() {
        UUID usuario = usuario();

        assertThatThrownBy(() -> inserir(usuario, 7001L, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("conta");
    }

    @Test
    void usuarioInexistenteDeveSerRecusado() {
        assertThatThrownBy(() -> inserir(UUID.randomUUID(), 8001L, "fulano"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_github_instalacao_usuario");
    }

    private static UUID usuario() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at)
                VALUES (?, ?, 'hash', 'Seed', now(), now())
                """, id, id + "@email.com");
        return id;
    }

    private static void inserir(UUID usuario, long installationId, String conta) {
        jdbc.update("""
                INSERT INTO github_instalacao (id, usuario_id, installation_id, conta, created_at)
                VALUES (?, ?, ?, ?, now())
                """, UUID.randomUUID(), usuario, installationId, conta);
    }

    private static long contar(String filtro) {
        return jdbc.queryForObject("SELECT count(*) FROM github_instalacao WHERE " + filtro, Long.class);
    }
}
