package com.controlerotina.integracao.google;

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

/** Constraints da V35 direto no banco: unicidade por usuário e por tarefa, cascatas e situação válida. */
@Testcontainers
class GoogleCalendarMigrationIT {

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
    void deveGravarConexaoEVinculo() {
        UUID usuario = usuario();
        UUID conexao = conexao(usuario);
        UUID tarefa = tarefa(usuario);

        vinculo(tarefa, conexao);

        assertThat(contar("google_calendar_evento", "conexao_id = '" + conexao + "'")).isEqualTo(1);
    }

    @Test
    void segundaConexaoDoMesmoUsuarioDeveViolarUnicidade() {
        UUID usuario = usuario();
        conexao(usuario);

        assertThatThrownBy(() -> conexao(usuario))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_google_calendar_conexao_usuario");
    }

    @Test
    void segundoVinculoDaMesmaTarefaDeveViolarAPk() {
        UUID usuario = usuario();
        UUID conexao = conexao(usuario);
        UUID tarefa = tarefa(usuario);
        vinculo(tarefa, conexao);

        assertThatThrownBy(() -> vinculo(tarefa, conexao)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(contar("google_calendar_evento", "tarefa_id = '" + tarefa + "'")).isEqualTo(1);
    }

    @Test
    void apagarUsuarioDeveApagarConexaoEVinculos() {
        UUID usuario = usuario();
        UUID conexao = conexao(usuario);
        UUID tarefa = tarefa(usuario);
        vinculo(tarefa, conexao);

        jdbc.update("DELETE FROM usuario WHERE id = ?", usuario);

        assertThat(contar("google_calendar_conexao", "id = '" + conexao + "'")).isZero();
        assertThat(contar("google_calendar_evento", "tarefa_id = '" + tarefa + "'")).isZero();
    }

    @Test
    void apagarTarefaDeveApagarSoOVinculoDela() {
        UUID usuario = usuario();
        UUID conexao = conexao(usuario);
        UUID a = tarefa(usuario);
        UUID b = tarefa(usuario);
        vinculo(a, conexao);
        vinculo(b, conexao);

        jdbc.update("DELETE FROM tarefa WHERE id = ?", a);

        assertThat(contar("google_calendar_evento", "conexao_id = '" + conexao + "'")).isEqualTo(1);
        assertThat(contar("google_calendar_conexao", "id = '" + conexao + "'")).isEqualTo(1);
    }

    @Test
    void apagarConexaoDeveApagarSeusVinculosSemTocarNaTarefa() {
        UUID usuario = usuario();
        UUID conexao = conexao(usuario);
        UUID tarefa = tarefa(usuario);
        vinculo(tarefa, conexao);

        jdbc.update("DELETE FROM google_calendar_conexao WHERE id = ?", conexao);

        assertThat(contar("google_calendar_evento", "tarefa_id = '" + tarefa + "'")).isZero();
        assertThat(contar("tarefa", "id = '" + tarefa + "'")).isEqualTo(1);
    }

    @Test
    void situacaoInvalidaDeveSerRecusada() {
        UUID usuario = usuario();

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO google_calendar_conexao (id, usuario_id, calendar_id, refresh_token_cifrado, situacao, created_at)
                VALUES (?, ?, 'c', 'x', 'QUEBRADA', now())
                """, UUID.randomUUID(), usuario))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_google_calendar_conexao_situacao");
    }

    @Test
    void usuarioInexistenteDeveSerRecusado() {
        assertThatThrownBy(() -> conexao(UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_google_calendar_conexao_usuario");
    }

    private static UUID usuario() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at)
                VALUES (?, ?, 'hash', 'Seed', now(), now())
                """, id, id + "@email.com");
        return id;
    }

    private static UUID conexao(UUID usuario) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO google_calendar_conexao (id, usuario_id, calendar_id, refresh_token_cifrado, situacao, created_at)
                VALUES (?, ?, 'cal', 'cifrado', 'ATIVA', now())
                """, id, usuario);
        return id;
    }

    private static UUID tarefa(UUID usuario) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, prazo, status, duracao_minutos, created_at, updated_at, deleted_at)
                VALUES (?, ?, 'T', '', 'MEDIA', NULL, 'PENDENTE', 60, now(), now(), NULL)
                """, id, usuario);
        return id;
    }

    private static void vinculo(UUID tarefa, UUID conexao) {
        jdbc.update("""
                INSERT INTO google_calendar_evento (tarefa_id, conexao_id, data_dia, titulo, sincronizado_em)
                VALUES (?, ?, '2026-12-10', 'T', now())
                """, tarefa, conexao);
    }

    private static long contar(String tabela, String filtro) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabela + " WHERE " + filtro, Long.class);
    }

    // ---------- V43: ocupação ----------

    @Test
    void conexaoAntigaDeveNascerSemPermissaoESemJanela() {
        UUID conexao = conexao(usuario());

        assertThat(contar("google_calendar_conexao", "id = '" + conexao
                + "' AND permissao_agenda = false AND ocupacao_inicio IS NULL AND ocupacao_fim IS NULL")).isEqualTo(1);
    }

    @Test
    void ocupacaoDeveTerUmaLinhaPorConexaoEDia() {
        UUID conexao = conexao(usuario());
        ocupacao(conexao);

        assertThatThrownBy(() -> ocupacao(conexao)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(contar("google_calendar_ocupacao", "conexao_id = '" + conexao + "'")).isEqualTo(1);
    }

    @Test
    void apagarConexaoDeveApagarAOcupacao() {
        UUID conexao = conexao(usuario());
        ocupacao(conexao);

        jdbc.update("DELETE FROM google_calendar_conexao WHERE id = ?", conexao);

        assertThat(contar("google_calendar_ocupacao", "conexao_id = '" + conexao + "'")).isZero();
    }

    private static void ocupacao(UUID conexao) {
        jdbc.update("INSERT INTO google_calendar_ocupacao (conexao_id, data_dia, minutos) VALUES (?, '2026-12-10', 60)",
                conexao);
    }
}
