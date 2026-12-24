package com.controlerotina.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/** V48: colunas do resumo por e-mail, com contas que já existiam antes da migração. */
@Testcontainers
class ResumoEmailMigrationIT {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static final UUID ANTIGA = UUID.randomUUID();

    @BeforeAll
    static void migrar() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).target("46").load().migrate();
        inserir(ANTIGA);
        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @Test
    void contaExistenteDeveFicarDesligadaESemEnvio() {
        assertThat(linha(ANTIGA)).containsEntry("resumo_email", false).containsEntry("resumo_email_enviado_em", null);
    }

    @Test
    void contaNovaDeveNascerDesligada() {
        UUID id = UUID.randomUUID();
        inserir(id);

        assertThat(linha(id)).containsEntry("resumo_email", false).containsEntry("resumo_email_enviado_em", null);
    }

    @Test
    void opcaoNulaDeveSerRecusadaSemAlterarALinha() {
        assertThatThrownBy(() -> jdbc.update("UPDATE usuario SET resumo_email = NULL WHERE id = ?", ANTIGA))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("resumo_email");
        assertThat(linha(ANTIGA)).containsEntry("resumo_email", false);
    }

    private static void inserir(UUID id) {
        jdbc.update("""
                INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at)
                VALUES (?, ?, 'hash', 'Seed', now(), now())
                """, id, id + "@email.com");
    }

    private static Map<String, Object> linha(UUID id) {
        return jdbc.queryForMap("SELECT * FROM usuario WHERE id = ?", id);
    }
}
