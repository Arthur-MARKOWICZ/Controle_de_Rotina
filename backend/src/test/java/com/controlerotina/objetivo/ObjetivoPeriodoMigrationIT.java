package com.controlerotina.objetivo;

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

/** V53: {@code objetivo.inicio} nulo nas metas existentes e CHECK de período. */
@Testcontainers
class ObjetivoPeriodoMigrationIT {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static UUID usuario;
    private static UUID antiga;

    @BeforeAll
    static void migrar() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).target("52").load().migrate();
        usuario = UUID.randomUUID();
        jdbc.update("""
                insert into usuario (id, email, senha_hash, nome, created_at, updated_at)
                values (?, 'migracao@email.com', 'hash', 'Migração', now(), now())
                """, usuario);
        antiga = UUID.randomUUID();
        jdbc.update("""
                insert into objetivo (id, usuario_id, titulo, prazo, status, created_at, updated_at)
                values (?, ?, 'Antiga', '2026-06-30', 'ATIVO', now(), now())
                """, antiga, usuario);
        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @Test
    void deveDeixarInicioNuloEPrazoIntactoNasMetasExistentes() {
        assertThat(jdbc.queryForMap("select inicio, prazo::text as prazo from objetivo where id = ?", antiga))
                .containsEntry("inicio", null)
                .containsEntry("prazo", "2026-06-30");
    }

    @Test
    void deveAceitarInicioIgualAoPrazo() {
        assertThat(inserir("2027-01-01", "2027-01-01")).isEqualTo(1);
    }

    @Test
    void deveAceitarSoInicio() {
        assertThat(inserir("2027-01-01", null)).isEqualTo(1);
    }

    @Test
    void deveAceitarSoPrazo() {
        assertThat(inserir(null, "2027-01-01")).isEqualTo(1);
    }

    @Test
    void deveRecusarInicioDepoisDoPrazoNaCriacao() {
        assertThatThrownBy(() -> inserir("2027-06-02", "2027-06-01"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_objetivo_periodo");
    }

    @Test
    void deveRecusarEdicaoQueInverteOPeriodoMantendoALinha() {
        assertThatThrownBy(() -> jdbc.update("update objetivo set inicio = '2026-07-01' where id = ?", antiga))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("select inicio from objetivo where id = ?", String.class, antiga)).isNull();
    }

    @Test
    void deveRecusarPrazoAnteriorAoInicioNaEdicao() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into objetivo (id, usuario_id, titulo, inicio, status, created_at, updated_at)
                values (?, ?, 'Só início', '2027-03-01', 'ATIVO', now(), now())
                """, id, usuario);

        assertThatThrownBy(() -> jdbc.update("update objetivo set prazo = '2027-02-28' where id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private int inserir(String inicio, String prazo) {
        return jdbc.update("""
                insert into objetivo (id, usuario_id, titulo, inicio, prazo, status, created_at, updated_at)
                values (?, ?, 'Nova', ?::date, ?::date, 'ATIVO', now(), now())
                """, UUID.randomUUID(), usuario, inicio, prazo);
    }
}
