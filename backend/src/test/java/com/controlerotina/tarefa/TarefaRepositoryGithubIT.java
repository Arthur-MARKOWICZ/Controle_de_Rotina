package com.controlerotina.tarefa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.usuario.DadosUsuarioSeeder;

/** UPDATE condicional {@code vincularIssueSeLivre}: só grava em tarefa do usuário, viva e ainda sem issue. */
@SpringBootTest
@Testcontainers
class TarefaRepositoryGithubIT {

    private static final Instant CRIADA = Instant.parse("2026-11-25T12:00:00Z");
    private static final Instant AGORA = Instant.parse("2026-11-26T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TarefaRepository tarefaRepository;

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
    void deveGravarOVinculoEmTarefaLivre() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));

        int linhas = vincular(tarefa, a, 42);

        assertThat(linhas).isEqualTo(1);
        Tarefa relida = tarefaRepository.findById(tarefa).orElseThrow();
        assertThat(relida.getGithubRepo()).isEqualTo("dono/app");
        assertThat(relida.getGithubIssueNumero()).isEqualTo(42);
        assertThat(relida.getGithubIssueUrl()).isEqualTo(url(42));
        assertThat(relida.getGithubIssueId()).isEqualTo(issueId(42));
        assertThat(relida.getUpdatedAt()).isEqualTo(AGORA);
    }

    @Test
    void naoDeveSobrescreverTarefaJaVinculada() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));
        vincular(tarefa, a, 42);

        int linhas = vincular(tarefa, a, 43);

        assertThat(linhas).isZero();
        assertThat(tarefaRepository.findById(tarefa).orElseThrow().getGithubIssueNumero()).isEqualTo(42);
    }

    @Test
    void naoDeveVincularTarefaApagada() {
        UUID a = novoUsuario();
        Tarefa apagada = nova(a);
        apagada.softDelete(CRIADA);
        UUID tarefa = salvar(apagada);

        assertThat(vincular(tarefa, a, 42)).isZero();
        assertThat(tarefaRepository.findById(tarefa).orElseThrow().getGithubRepo()).isNull();
    }

    @Test
    void deveVincularSoUmaVezComDoisPedidosSimultaneos() throws Exception {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));
        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> primeiro = () -> {
                largada.await();
                return vincular(tarefa, a, 42);
            };
            Callable<Integer> segundo = () -> {
                largada.await();
                return vincular(tarefa, a, 43);
            };
            Future<Integer> f1 = pool.submit(primeiro);
            Future<Integer> f2 = pool.submit(segundo);
            largada.countDown();

            assertThat(f1.get() + f2.get()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(tarefaRepository.findById(tarefa).orElseThrow().getGithubIssueNumero()).isIn(42, 43);
    }

    @Test
    void naoDeveVincularTarefaDeOutroUsuario() {
        UUID a = novoUsuario();
        UUID b = novoUsuario();
        UUID tarefa = salvar(nova(a));

        assertThat(vincular(tarefa, b, 42)).isZero();
        assertThat(tarefaRepository.findById(tarefa).orElseThrow().getGithubRepo()).isNull();
    }

    @Test
    void deveViolarUnicidadeQuandoAIssueJaEstaEmOutraTarefa() {
        UUID a = novoUsuario();
        UUID primeira = salvar(nova(a));
        UUID segunda = salvar(nova(a));
        vincular(primeira, a, 42);

        assertThatThrownBy(() -> vincular(segunda, a, 42))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_tarefa_github_issue");
        assertThat(tarefaRepository.findById(segunda).orElseThrow().getGithubRepo()).isNull();
    }

    @Test
    void deveViolarCheckComRepoForaDoFormato() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));

        assertThatThrownBy(() -> tx.execute(s -> tarefaRepository.vincularIssueSeLivre(
                tarefa, a, "Dono/App", 42, url(42), issueId(42), AGORA)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_tarefa_github_repo");
        assertThat(tarefaRepository.findById(tarefa).orElseThrow().getGithubRepo()).isNull();
    }

    @Test
    void deveEncontrarTarefaAtivaPeloGithubIssueId() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));
        vincular(tarefa, a, 42);

        assertThat(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(a, issueId(42)))
                .map(Tarefa::getId)
                .contains(tarefa);
    }

    @Test
    void deveEncontrarTarefaAtivaPeloRepoENumero() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));
        vincular(tarefa, a, 42);

        assertThat(tarefaRepository.findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull(
                        a, "dono/app", 42))
                .map(Tarefa::getId)
                .contains(tarefa);
    }

    @Test
    void naoDeveEncontrarTarefaSoftDeletedPelosFindersGithub() {
        UUID a = novoUsuario();
        Tarefa apagada = nova(a);
        UUID tarefa = salvar(apagada);
        vincular(tarefa, a, 42);
        tx.executeWithoutResult(s -> {
            Tarefa relida = tarefaRepository.findById(tarefa).orElseThrow();
            relida.softDelete(AGORA);
            tarefaRepository.saveAndFlush(relida);
        });

        assertThat(tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(a, issueId(42)))
                .isEmpty();
        assertThat(tarefaRepository.findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull(
                        a, "dono/app", 42))
                .isEmpty();
        assertThat(tarefaRepository.existsByUsuarioIdAndGithubIssueId(a, issueId(42))).isTrue();
    }

    private int vincular(UUID tarefa, UUID usuario, int numero) {
        return tx.execute(s -> tarefaRepository.vincularIssueSeLivre(
                tarefa, usuario, "dono/app", numero, url(numero), issueId(numero), AGORA));
    }

    private static String url(int numero) {
        return "https://github.com/dono/app/issues/" + numero;
    }

    private static long issueId(int numero) {
        return 90_000L + numero;
    }

    private UUID novoUsuario() {
        return seeder.criarUsuario("gh-repo-" + UUID.randomUUID() + "@email.com");
    }

    private static Tarefa nova(UUID usuario) {
        return new Tarefa(UUID.randomUUID(), usuario, "Tarefa", "", Prioridade.MEDIA,
                null, StatusTarefa.PENDENTE, 60, CRIADA, CRIADA);
    }

    private UUID salvar(Tarefa tarefa) {
        return tx.execute(s -> tarefaRepository.saveAndFlush(tarefa).getId());
    }

    // ---------- falha da criação automática de issue ----------

    private String erroAuto(UUID tarefa) {
        return jdbc.queryForObject("SELECT github_issue_auto_erro FROM tarefa WHERE id = ?", String.class, tarefa);
    }

    @Test
    void deveRegistrarOCodigoDaFalhaEmTarefaLivre() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));

        int linhas = tarefaRepository.registrarFalhaIssueAuto(tarefa, a, "GITHUB_INDISPONIVEL");

        assertThat(linhas).isEqualTo(1);
        assertThat(erroAuto(tarefa)).isEqualTo("GITHUB_INDISPONIVEL");
        assertThat(tarefaRepository.findById(tarefa).orElseThrow().getGithubIssueAutoErro()).isEqualTo("GITHUB_INDISPONIVEL");
    }

    @Test
    void vincularIssueDeveLimparOCodigoDaFalha() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));
        tarefaRepository.registrarFalhaIssueAuto(tarefa, a, "PERMISSAO_AUSENTE");

        assertThat(vincular(tarefa, a, 42)).isEqualTo(1);

        assertThat(erroAuto(tarefa)).isNull();
    }

    @Test
    void naoDeveRegistrarFalhaEmTarefaDeOutroUsuario() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));

        int linhas = tarefaRepository.registrarFalhaIssueAuto(tarefa, novoUsuario(), "PERMISSAO_AUSENTE");

        assertThat(linhas).isZero();
        assertThat(erroAuto(tarefa)).isNull();
    }

    @Test
    void naoDeveRegistrarFalhaEmTarefaJaVinculada() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));
        vincular(tarefa, a, 43);

        int linhas = tarefaRepository.registrarFalhaIssueAuto(tarefa, a, "GITHUB_INDISPONIVEL");

        assertThat(linhas).isZero();
        assertThat(erroAuto(tarefa)).isNull();
    }

    @Test
    void naoDeveRegistrarFalhaEmTarefaApagada() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));
        jdbc.update("UPDATE tarefa SET deleted_at = now() WHERE id = ?", tarefa);

        int linhas = tarefaRepository.registrarFalhaIssueAuto(tarefa, a, "GITHUB_INDISPONIVEL");

        assertThat(linhas).isZero();
        assertThat(erroAuto(tarefa)).isNull();
    }

    @Test
    void naoDeveRegistrarCodigoMaiorQueACelula() {
        UUID a = novoUsuario();
        UUID tarefa = salvar(nova(a));

        assertThatThrownBy(() -> tarefaRepository.registrarFalhaIssueAuto(tarefa, a, "X".repeat(31)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(erroAuto(tarefa)).isNull();
    }
}
