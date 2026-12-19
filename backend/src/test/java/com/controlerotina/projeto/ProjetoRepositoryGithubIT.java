package com.controlerotina.projeto;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.usuario.DadosUsuarioSeeder;

/** Busca por repo e desligamento em lote dos repos do usuário (desconexão da conta GitHub). */
@SpringBootTest
@Testcontainers
class ProjetoRepositoryGithubIT {

    private static final Instant CRIADO = Instant.parse("2026-11-01T12:00:00Z");
    private static final Instant AGORA = Instant.parse("2026-11-26T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    ProjetoRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    DadosUsuarioSeeder seeder;

    @BeforeEach
    void setUp() {
        seeder = new DadosUsuarioSeeder(jdbc);
    }

    @Test
    void deveDesligarTodosOsProjetosComRepoDoUsuario() {
        UUID usuario = novoUsuario();
        UUID a = projeto(usuario, "ATIVO", 10L, "dono/app");
        UUID b = projeto(usuario, "ATIVO", 11L, "dono/site");

        Integer alterados = tx.execute(s -> repository.desligarReposGithub(usuario, AGORA));

        assertThat(alterados).isEqualTo(2);
        assertThat(linha(a)).containsEntry("github_repo_id", null).containsEntry("github_repo", null);
        assertThat(linha(b)).containsEntry("github_repo_id", null).containsEntry("github_repo", null);
        assertThat(((Timestamp) linha(a).get("updated_at")).toInstant()).isEqualTo(AGORA);
    }

    @Test
    void naoDeveMexerEmProjetosDeOutroUsuario() {
        UUID usuario = novoUsuario();
        UUID outro = novoUsuario();
        projeto(usuario, "ATIVO", 10L, "dono/app");
        UUID doOutro = projeto(outro, "ATIVO", 10L, "dono/app");

        tx.execute(s -> repository.desligarReposGithub(usuario, AGORA));

        assertThat(linha(doOutro)).containsEntry("github_repo_id", 10L);
        assertThat(((Timestamp) linha(doOutro).get("updated_at")).toInstant()).isEqualTo(CRIADO);
    }

    @Test
    void naoDeveAlterarUpdatedAtDeProjetoSemRepo() {
        UUID usuario = novoUsuario();
        UUID semRepo = projeto(usuario, "ATIVO", null, null);

        Integer alterados = tx.execute(s -> repository.desligarReposGithub(usuario, AGORA));

        assertThat(alterados).isZero();
        assertThat(((Timestamp) linha(semRepo).get("updated_at")).toInstant()).isEqualTo(CRIADO);
    }

    @Test
    void deveIncluirProjetosArquivados() {
        UUID usuario = novoUsuario();
        UUID arquivado = projeto(usuario, "ARQUIVADO", 12L, "dono/velho");

        tx.execute(s -> repository.desligarReposGithub(usuario, AGORA));

        assertThat(linha(arquivado)).containsEntry("github_repo_id", null);
    }

    @Test
    void deveAcharProjetoPeloRepoDoUsuario() {
        UUID usuario = novoUsuario();
        UUID projeto = projeto(usuario, "ARQUIVADO", 13L, "dono/app");

        assertThat(repository.findByUsuarioIdAndGithubRepoId(usuario, 13L))
                .get().extracting(p -> p.getId()).isEqualTo(projeto);
    }

    @Test
    void naoDeveAcharRepoDeOutroUsuario() {
        UUID dono = novoUsuario();
        UUID outro = novoUsuario();
        projeto(dono, "ATIVO", 14L, "dono/app");

        assertThat(repository.findByUsuarioIdAndGithubRepoId(outro, 14L)).isEmpty();
    }

    @Test
    void naoDeveAcharRepoQueNinguemLigou() {
        UUID usuario = novoUsuario();
        projeto(usuario, "ATIVO", 15L, "dono/app");

        assertThat(repository.findByUsuarioIdAndGithubRepoId(usuario, 999L)).isEmpty();
    }

    @Test
    void deveDesligarApenasReposInformados() {
        UUID usuario = novoUsuario();
        UUID a = projeto(usuario, "ATIVO", 10L, "dono/app");
        UUID b = projeto(usuario, "ATIVO", 20L, "dono/site");

        Integer alterados = tx.execute(s ->
                repository.desligarReposGithubPorIds(usuario, java.util.List.of(10L), AGORA));

        assertThat(alterados).isEqualTo(1);
        assertThat(linha(a)).containsEntry("github_repo_id", null).containsEntry("github_repo", null);
        assertThat(linha(b)).containsEntry("github_repo_id", 20L).containsEntry("github_repo", "dono/site");
    }

    @Test
    void desligarPorIdsDeveIncluirArquivados() {
        UUID usuario = novoUsuario();
        UUID arquivado = projeto(usuario, "ARQUIVADO", 12L, "dono/velho");

        tx.execute(s -> repository.desligarReposGithubPorIds(usuario, java.util.List.of(12L), AGORA));

        assertThat(linha(arquivado)).containsEntry("github_repo_id", null);
    }

    private UUID novoUsuario() {
        return seeder.criarUsuario("repo-" + UUID.randomUUID() + "@email.com");
    }

    private UUID projeto(UUID usuario, String status, Long repoId, String repo) {
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(CRIADO);
        jdbc.update("""
                INSERT INTO projeto (id, usuario_id, nome, status, created_at, updated_at, github_repo_id, github_repo)
                VALUES (?, ?, 'P', ?, ?, ?, ?, ?)
                """, id, usuario, status, ts, ts, repoId, repo);
        return id;
    }

    private Map<String, Object> linha(UUID projeto) {
        return jdbc.queryForMap("SELECT github_repo_id, github_repo, updated_at FROM projeto WHERE id = ?", projeto);
    }

    // ---------- opções de sincronização automática zeradas junto do repo ----------

    private UUID projetoComSync(UUID usuario, long repoId, String repo) {
        UUID id = projeto(usuario, "ATIVO", repoId, repo);
        jdbc.update("UPDATE projeto SET github_criar_tarefa_auto = TRUE, github_criar_issue_auto = TRUE WHERE id = ?", id);
        return id;
    }

    private Map<String, Object> sync(UUID projeto) {
        return jdbc.queryForMap(
                "SELECT github_criar_tarefa_auto, github_criar_issue_auto FROM projeto WHERE id = ?", projeto);
    }

    @Test
    void desligarTodosOsReposDeveZerarAsOpcoesSemViolarACheck() {
        UUID usuario = novoUsuario();
        UUID a = projetoComSync(usuario, 10L, "dono/app");

        Integer alterados = tx.execute(s -> repository.desligarReposGithub(usuario, AGORA));

        assertThat(alterados).isEqualTo(1);
        assertThat(sync(a)).containsEntry("github_criar_tarefa_auto", false).containsEntry("github_criar_issue_auto", false);
    }

    @Test
    void desligarPorIdsDeveZerarSoAsOpcoesDosReposIndicados() {
        UUID usuario = novoUsuario();
        UUID a = projetoComSync(usuario, 10L, "dono/app");
        UUID b = projetoComSync(usuario, 11L, "dono/site");

        Integer alterados = tx.execute(s -> repository.desligarReposGithubPorIds(usuario, java.util.List.of(10L), AGORA));

        assertThat(alterados).isEqualTo(1);
        assertThat(sync(a)).containsEntry("github_criar_tarefa_auto", false).containsEntry("github_criar_issue_auto", false);
        assertThat(sync(b)).containsEntry("github_criar_tarefa_auto", true).containsEntry("github_criar_issue_auto", true);
    }

    @Test
    void desligarReposDeOutroUsuarioNaoDeveZerarAsOpcoes() {
        UUID usuario = novoUsuario();
        UUID doOutro = projetoComSync(novoUsuario(), 10L, "dono/app");

        tx.execute(s -> repository.desligarReposGithub(usuario, AGORA));
        tx.execute(s -> repository.desligarReposGithubPorIds(usuario, java.util.List.of(10L), AGORA));

        assertThat(sync(doOutro)).containsEntry("github_criar_tarefa_auto", true).containsEntry("github_criar_issue_auto", true);
    }
}
