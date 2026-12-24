package com.controlerotina.integracao.notion;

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

/** Constraints da migração do Notion direto no banco. */
@Testcontainers
class NotionMigrationIT {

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
    void apagarUsuarioDeveApagarSoAConexaoDele() {
        UUID a = usuario();
        UUID b = usuario();
        conexao(a);
        conexao(b);

        jdbc.update("DELETE FROM usuario WHERE id = ?", a);

        assertThat(contarConexoes(a)).isZero();
        assertThat(contarConexoes(b)).isEqualTo(1);
    }

    @Test
    void segundaConexaoDoMesmoUsuarioDeveViolarUnicidade() {
        UUID usuario = usuario();
        conexao(usuario);

        assertThatThrownBy(() -> conexao(usuario))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_notion_conexao_usuario");
    }

    @Test
    void conexaoDeUsuarioInexistenteDeveSerRecusada() {
        assertThatThrownBy(() -> conexao(UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_notion_conexao_usuario");
    }

    @Test
    void mesmaPaginaDoMesmoUsuarioDeveViolarUnicidadeAteComTarefaApagada() {
        UUID usuario = usuario();
        tarefa(usuario, "p1", true);

        assertThatThrownBy(() -> tarefa(usuario, "p1", false))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_tarefa_usuario_notion_page");
    }

    @Test
    void mesmaPaginaEmUsuariosDiferentesDeveCoexistir() {
        UUID a = usuario();
        UUID b = usuario();

        tarefa(a, "p2", false);
        tarefa(b, "p2", false);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE notion_page_id = 'p2'", Long.class))
                .isEqualTo(2);
    }

    @Test
    void tarefasSemPaginaNaoDevemColidir() {
        UUID usuario = usuario();

        tarefa(usuario, null, false);
        tarefa(usuario, null, false);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM tarefa WHERE usuario_id = ?", Long.class, usuario))
                .isEqualTo(2);
    }

    private static UUID usuario() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO usuario (id, email, senha_hash, nome, created_at, updated_at)
                VALUES (?, ?, 'hash', 'Seed', now(), now())
                """, id, id + "@email.com");
        return id;
    }

    private static void conexao(UUID usuario) {
        jdbc.update("""
                INSERT INTO notion_conexao (id, usuario_id, token_cifrado, created_at)
                VALUES (?, ?, 'cifrado', now())
                """, UUID.randomUUID(), usuario);
    }

    private static void tarefa(UUID usuario, String pagina, boolean apagada) {
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, status, duracao_minutos,
                                    created_at, updated_at, deleted_at, notion_page_id)
                VALUES (?, ?, 't', '', 'MEDIA', 'PENDENTE', 30, now(), now(),
                        CASE WHEN ? THEN now() END, ?)
                """, UUID.randomUUID(), usuario, apagada, pagina);
    }

    private static long contarConexoes(UUID usuario) {
        return jdbc.queryForObject("SELECT count(*) FROM notion_conexao WHERE usuario_id = ?", Long.class, usuario);
    }
}
