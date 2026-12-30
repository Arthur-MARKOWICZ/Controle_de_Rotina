package com.controlerotina.auth;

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

/** V51: contas anteriores nascem não confirmadas, sem token (nenhum envio em massa). */
@Testcontainers
class VerificacaoEmailMigrationIT {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static final UUID ANTIGA = UUID.randomUUID();

    @BeforeAll
    static void migrar() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).target("50").load().migrate();
        jdbc.update("""
                INSERT INTO usuario (id, email, senha_hash, nome, resumo_email, created_at, updated_at)
                VALUES (?, 'antiga@email.com', 'hash', 'Seed', true, now(), now())
                """, ANTIGA);
        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @Test
    void contaExistenteDeveFicarNaoConfirmadaMantendoOResumo() {
        assertThat(jdbc.queryForMap("SELECT email_verificado_em, resumo_email FROM usuario WHERE id = ?", ANTIGA))
                .containsEntry("email_verificado_em", null)
                .containsEntry("resumo_email", true);
    }

    @Test
    void migracaoNaoDeveCriarTokens() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM email_verificacao_token", Integer.class)).isZero();
    }

    @Test
    void hashDoTokenDeveSerUnico() {
        inserirToken("h-repetido");

        assertThatThrownBy(() -> inserirToken("h-repetido")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void excluirAContaDeveApagarOsTokens() {
        UUID outra = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at)
                VALUES (?, 'outra@email.com', 'hash', 'Seed', now(), now())
                """, outra);
        jdbc.update("""
                INSERT INTO email_verificacao_token (id, usuario_id, email, token_hash, expires_at, created_at)
                VALUES (?, ?, 'outra@email.com', 'h-outra', now(), now())
                """, UUID.randomUUID(), outra);

        jdbc.update("DELETE FROM usuario WHERE id = ?", outra);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM email_verificacao_token WHERE usuario_id = ?",
                Integer.class, outra)).isZero();
    }

    private static void inserirToken(String hash) {
        jdbc.update("""
                INSERT INTO email_verificacao_token (id, usuario_id, email, token_hash, expires_at, created_at)
                VALUES (?, ?, 'antiga@email.com', ?, now(), now())
                """, UUID.randomUUID(), ANTIGA, hash);
    }
}
