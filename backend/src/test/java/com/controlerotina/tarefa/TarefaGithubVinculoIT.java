package com.controlerotina.tarefa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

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
import com.controlerotina.usuario.repository.UsuarioRepository;

/**
 * Vínculo tarefa ↔ issue gravado pelo método de domínio e persistido via JPA:
 * unicidade por usuário (inclusive com tarefa apagada), normalização do repo e limpeza com a conta.
 */
@SpringBootTest
@Testcontainers
class TarefaGithubVinculoIT {

    private static final Instant AGORA = Instant.parse("2026-11-25T12:00:00Z");
    private static final String URL = "https://github.com/dono/repo/issues/12";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TarefaRepository tarefaRepository;

    @Autowired
    UsuarioRepository usuarioRepository;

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
    void devePersistirERelerOVinculo() {
        UUID a = novoUsuario();
        UUID tarefa = salvarVinculada(a, "Dono/Repo", 12);

        Tarefa relida = tarefaRepository.findById(tarefa).orElseThrow();

        assertThat(relida.getGithubRepo()).isEqualTo("dono/repo");
        assertThat(relida.getGithubIssueNumero()).isEqualTo(12);
        assertThat(relida.getGithubIssueUrl()).isEqualTo(URL);
    }

    @Test
    void naoDeveLigarSegundaTarefaQuandoAPrimeiraEstaApagada() {
        UUID a = novoUsuario();
        UUID primeira = salvarVinculada(a, "dono/repo", 12);
        tx.executeWithoutResult(s -> tarefaRepository.findById(primeira).orElseThrow().softDelete(AGORA));
        UUID segunda = salvar(nova(a));

        assertThatThrownBy(() -> vincular(segunda, "dono/repo", 12))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(tarefaRepository.findById(segunda).orElseThrow().getGithubRepo()).isNull();
    }

    @Test
    void deveColidirQuandoRepoDifereSoNaCaixa() {
        UUID a = novoUsuario();
        salvarVinculada(a, "Dono/Repo", 12);
        UUID segunda = salvar(nova(a));

        assertThatThrownBy(() -> vincular(segunda, "dono/repo", 12))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(tarefaRepository.findById(segunda).orElseThrow().getGithubIssueNumero()).isNull();
    }

    @Test
    void devePermitirQueOutroUsuarioLigueAMesmaIssue() {
        UUID a = novoUsuario();
        UUID b = novoUsuario();
        salvarVinculada(a, "dono/repo", 12);

        UUID deB = salvarVinculada(b, "dono/repo", 12);

        assertThat(tarefaRepository.findById(deB).orElseThrow().getGithubIssueNumero()).isEqualTo(12);
    }

    @Test
    void deveApagarVinculoComAContaELiberarAIssue() {
        UUID a = novoUsuario();
        UUID tarefa = salvarVinculada(a, "dono/repo", 12);

        tx.execute(s -> usuarioRepository.excluirPorId(a));

        assertThat(tarefaRepository.findById(tarefa)).isEmpty();
        UUID novo = novoUsuario();
        assertThat(salvarVinculada(novo, "dono/repo", 12)).isNotNull();
    }

    private UUID novoUsuario() {
        return seeder.criarUsuario("gh-" + UUID.randomUUID() + "@email.com");
    }

    private static Tarefa nova(UUID usuario) {
        return new Tarefa(UUID.randomUUID(), usuario, "Tarefa", "", Prioridade.MEDIA,
                null, StatusTarefa.PENDENTE, 60, AGORA, AGORA);
    }

    private UUID salvar(Tarefa tarefa) {
        return tx.execute(s -> tarefaRepository.saveAndFlush(tarefa).getId());
    }

    private UUID salvarVinculada(UUID usuario, String repo, int numero) {
        Tarefa tarefa = nova(usuario);
        tarefa.vincularIssueGithub(repo, numero, URL, issueIdDe(repo, numero), AGORA);
        return salvar(tarefa);
    }

    private void vincular(UUID tarefaId, String repo, int numero) {
        tx.executeWithoutResult(s -> {
            Tarefa tarefa = tarefaRepository.findById(tarefaId).orElseThrow();
            tarefa.vincularIssueGithub(repo, numero, URL, issueIdDe(repo, numero), AGORA);
            tarefaRepository.flush();
        });
    }

    private static long issueIdDe(String repo, int numero) {
        return Math.abs((long) repo.hashCode()) * 1_000_000L + numero;
    }
}
