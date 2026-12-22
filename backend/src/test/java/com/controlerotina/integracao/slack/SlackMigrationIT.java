package com.controlerotina.integracao.slack;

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

/** Constraints da V41 direto no banco. O update condicional de ultimo_envio está em SlackResumoJobIT. */
@Testcontainers
class SlackMigrationIT {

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
    void deveGravarConexaoComDestinoErroEEnvioNulos() {
        UUID usuario = usuario();
        conexao(usuario, "ATIVA");

        var linha = jdbc.queryForMap("SELECT * FROM slack_conexao WHERE usuario_id = ?", usuario);

        assertThat(linha).containsEntry("canal", null).containsEntry("canal_id", null)
                .containsEntry("erro_envio", null).containsEntry("ultimo_envio", null);
    }

    @Test
    void segundaConexaoDoMesmoUsuarioDeveViolarUnicidade() {
        UUID usuario = usuario();
        conexao(usuario, "ATIVA");

        assertThatThrownBy(() -> conexao(usuario, "ATIVA"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_slack_conexao_usuario");
        assertThat(contar(usuario)).isEqualTo(1);
    }

    @Test
    void apagarUsuarioDeveApagarSoAConexaoDele() {
        UUID a = usuario();
        UUID b = usuario();
        conexao(a, "ATIVA");
        conexao(b, "ATIVA");

        jdbc.update("DELETE FROM usuario WHERE id = ?", a);

        assertThat(contar(a)).isZero();
        assertThat(contar(b)).isEqualTo(1);
    }

    @Test
    void situacaoInvalidaDeveSerRecusada() {
        UUID usuario = usuario();

        assertThatThrownBy(() -> conexao(usuario, "QUEBRADA"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_slack_conexao_situacao");
    }

    @Test
    void usuarioInexistenteDeveSerRecusado() {
        assertThatThrownBy(() -> conexao(UUID.randomUUID(), "ATIVA"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_slack_conexao_usuario");
    }

    @Test
    void doisUsuariosDoMesmoWorkspaceDevemCoexistir() {
        UUID a = usuario();
        UUID b = usuario();

        conexao(a, "ATIVA");
        conexao(b, "REVOGADA");

        assertThat(contar(a) + contar(b)).isEqualTo(2);
    }

    private static UUID usuario() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at)
                VALUES (?, ?, 'hash', 'Seed', now(), now())
                """, id, id + "@email.com");
        return id;
    }

    private static void conexao(UUID usuario, String situacao) {
        jdbc.update("""
                INSERT INTO slack_conexao (id, usuario_id, team_id, slack_user_id, bot_token_cifrado, situacao, created_at)
                VALUES (?, ?, 'T1', 'U1', 'cifrado', ?, now())
                """, UUID.randomUUID(), usuario, situacao);
    }

    private static long contar(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM slack_conexao WHERE usuario_id = ?", Long.class, usuario);
    }
}
