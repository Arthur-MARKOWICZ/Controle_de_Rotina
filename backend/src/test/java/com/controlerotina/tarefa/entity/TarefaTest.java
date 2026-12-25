package com.controlerotina.tarefa.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class TarefaTest {

    private static final Instant CRIADA = Instant.parse("2026-11-01T12:00:00Z");
    private static final Instant FINALIZADA = Instant.parse("2026-11-05T12:00:00Z");
    private static final Instant DEPOIS = Instant.parse("2026-11-06T12:00:00Z");
    private static final Instant REFINALIZADA = Instant.parse("2026-11-09T12:00:00Z");

    @Test
    void deveNascerSemDataDeFinalizacao() {
        assertThat(nova().getFinalizadaEm()).isNull();
    }

    @Test
    void deveGravarOInstanteAoFinalizar() {
        Tarefa tarefa = nova();

        tarefa.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, FINALIZADA);

        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.FINALIZADA);
        assertThat(tarefa.getFinalizadaEm()).isEqualTo(FINALIZADA);
    }

    @Test
    void naoDeveMudarADataQuandoFinalizadaRecebeFinalizadaDeNovo() {
        Tarefa tarefa = nova();
        tarefa.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, FINALIZADA);

        tarefa.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, DEPOIS);

        assertThat(tarefa.getFinalizadaEm()).isEqualTo(FINALIZADA);
        assertThat(tarefa.getUpdatedAt()).isEqualTo(DEPOIS);
    }

    @Test
    void deveLimparADataAoReabrir() {
        Tarefa tarefa = nova();
        tarefa.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, FINALIZADA);

        tarefa.atualizar(null, null, null, null, StatusTarefa.PENDENTE, null, DEPOIS);

        assertThat(tarefa.getFinalizadaEm()).isNull();
    }

    @Test
    void deveLimparADataAoCancelarTarefaFinalizada() {
        Tarefa tarefa = nova();
        tarefa.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, FINALIZADA);

        tarefa.atualizar(null, null, null, null, StatusTarefa.CANCELADA, null, DEPOIS);

        assertThat(tarefa.getFinalizadaEm()).isNull();
    }

    @Test
    void deveGravarOInstanteNovoAoFinalizarDeNovoDepoisDeReabrir() {
        Tarefa tarefa = nova();
        tarefa.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, FINALIZADA);
        tarefa.atualizar(null, null, null, null, StatusTarefa.PENDENTE, null, DEPOIS);

        tarefa.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, REFINALIZADA);

        assertThat(tarefa.getFinalizadaEm()).isEqualTo(REFINALIZADA);
    }

    @Test
    void naoDeveMexerNaDataQuandoStatusNaoVem() {
        Tarefa tarefa = nova();
        tarefa.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, FINALIZADA);

        tarefa.atualizar("Novo título", null, null, null, null, null, DEPOIS);

        assertThat(tarefa.getTitulo()).isEqualTo("Novo título");
        assertThat(tarefa.getFinalizadaEm()).isEqualTo(FINALIZADA);
    }

    @Test
    void naoDeveCriarDataQuandoOStatusAbertoMudaEntreAbertos() {
        Tarefa tarefa = nova();

        tarefa.atualizar(null, null, null, null, StatusTarefa.EM_PROGRESSO, null, DEPOIS);

        assertThat(tarefa.getFinalizadaEm()).isNull();
    }

    private static final String URL_ISSUE = "https://github.com/dono/repo/issues/12";
    private static final long ISSUE_ID = 9_012L;

    @Test
    void deveVincularIssueGithubEAtualizarUpdatedAt() {
        Tarefa tarefa = nova();

        tarefa.vincularIssueGithub("dono/repo", 12, URL_ISSUE, ISSUE_ID, DEPOIS);

        assertThat(tarefa.getGithubRepo()).isEqualTo("dono/repo");
        assertThat(tarefa.getGithubIssueNumero()).isEqualTo(12);
        assertThat(tarefa.getGithubIssueUrl()).isEqualTo(URL_ISSUE);
        assertThat(tarefa.getGithubIssueId()).isEqualTo(ISSUE_ID);
        assertThat(tarefa.getUpdatedAt()).isEqualTo(DEPOIS);
    }

    @Test
    void deveNormalizarRepoComEspacosEMaiusculas() {
        Tarefa tarefa = nova();

        tarefa.vincularIssueGithub(" Dono/Repo ", 12, URL_ISSUE, ISSUE_ID, DEPOIS);

        assertThat(tarefa.getGithubRepo()).isEqualTo("dono/repo");
    }

    @Test
    void devePermitirVincularTarefaApagada() {
        Tarefa tarefa = nova();
        tarefa.softDelete(FINALIZADA);

        tarefa.vincularIssueGithub("dono/repo", 12, URL_ISSUE, ISSUE_ID, DEPOIS);

        assertThat(tarefa.getGithubIssueNumero()).isEqualTo(12);
        assertThat(tarefa.getGithubIssueId()).isEqualTo(ISSUE_ID);
        assertThat(tarefa.getDeletedAt()).isEqualTo(FINALIZADA);
    }

    @Test
    void naoDeveAlterarNadaQuandoVinculoRecusado() {
        Tarefa tarefa = nova();

        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono/repo", 12, "http://github.com/dono/repo/issues/12", ISSUE_ID, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(tarefa.getGithubRepo()).isNull();
        assertThat(tarefa.getGithubIssueNumero()).isNull();
        assertThat(tarefa.getGithubIssueUrl()).isNull();
        assertThat(tarefa.getGithubIssueId()).isNull();
        assertThat(tarefa.getUpdatedAt()).isEqualTo(CRIADA);
    }

    @Test
    void deveRecusarRepoSemBarraOuNulo() {
        Tarefa tarefa = nova();

        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono", 12, URL_ISSUE, ISSUE_ID, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tarefa.vincularIssueGithub(null, 12, URL_ISSUE, ISSUE_ID, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveRecusarNumeroMenorQueUm() {
        Tarefa tarefa = nova();

        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono/repo", 0, URL_ISSUE, ISSUE_ID, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono/repo", -3, URL_ISSUE, ISSUE_ID, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveRecusarIssueIdMenorQueUm() {
        Tarefa tarefa = nova();

        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono/repo", 12, URL_ISSUE, 0, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono/repo", 12, URL_ISSUE, -9, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(tarefa.getGithubIssueId()).isNull();
    }

    @Test
    void deveRecusarUrlDeOutroHostOuEsquema() {
        Tarefa tarefa = nova();

        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono/repo", 12, "https://evil.example/dono/repo/issues/12", ISSUE_ID, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono/repo", 12, "javascript:alert(1)", ISSUE_ID, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono/repo", 12, null, ISSUE_ID, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveRecusarSegundoVinculoSemAlterarOPrimeiro() {
        Tarefa tarefa = nova();
        tarefa.vincularIssueGithub("dono/repo", 12, URL_ISSUE, ISSUE_ID, DEPOIS);

        assertThatThrownBy(() -> tarefa.vincularIssueGithub("dono/outro", 5, "https://github.com/dono/outro/issues/5", 9_005L, REFINALIZADA))
                .isInstanceOf(IllegalStateException.class);

        assertThat(tarefa.getGithubRepo()).isEqualTo("dono/repo");
        assertThat(tarefa.getGithubIssueNumero()).isEqualTo(12);
        assertThat(tarefa.getGithubIssueId()).isEqualTo(ISSUE_ID);
        assertThat(tarefa.getUpdatedAt()).isEqualTo(DEPOIS);
    }

    @Test
    void deveLimparPrazoETirarAtraso() {
        Tarefa tarefa = nova();
        tarefa.atualizar(null, null, null, Instant.parse("2026-10-01T12:00:00Z"), StatusTarefa.ATRASADA, null, DEPOIS);

        tarefa.limparPrazo(REFINALIZADA);

        assertThat(tarefa.getPrazo()).isNull();
        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.PENDENTE);
        assertThat(tarefa.getUpdatedAt()).isEqualTo(REFINALIZADA);
    }

    @Test
    void deveLimparPrazoSemMudarStatusPendente() {
        Tarefa tarefa = nova();
        tarefa.atualizar(null, null, null, Instant.parse("2026-12-01T12:00:00Z"), null, null, DEPOIS);

        tarefa.limparPrazo(REFINALIZADA);

        assertThat(tarefa.getPrazo()).isNull();
        assertThat(tarefa.getStatus()).isEqualTo(StatusTarefa.PENDENTE);
    }

    private static Tarefa nova() {
        return new Tarefa(UUID.randomUUID(), UUID.randomUUID(), "Tarefa", "", Prioridade.MEDIA,
                null, StatusTarefa.PENDENTE, 60, CRIADA, CRIADA);
    }
}
