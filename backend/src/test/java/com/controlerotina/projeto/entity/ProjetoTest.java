package com.controlerotina.projeto.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ProjetoTest {

    private static final Instant CRIADO = Instant.parse("2026-11-01T12:00:00Z");
    private static final Instant DEPOIS = Instant.parse("2026-11-02T03:00:00Z");

    private Projeto novo() {
        return new Projeto(UUID.randomUUID(), UUID.randomUUID(), "P", null, StatusProjeto.ATIVO, CRIADO, CRIADO);
    }

    @Test
    void deveLigarRepoEGuardarNomeNormalizado() {
        Projeto projeto = novo();

        projeto.ligarRepoGithub(10L, "dono/app", DEPOIS);

        assertThat(projeto.getGithubRepoId()).isEqualTo(10L);
        assertThat(projeto.getGithubRepo()).isEqualTo("dono/app");
        assertThat(projeto.getUpdatedAt()).isEqualTo(DEPOIS);
    }

    @Test
    void deveNormalizarEspacosEMaiusculas() {
        Projeto projeto = novo();

        projeto.ligarRepoGithub(10L, " Dono/App ", DEPOIS);

        assertThat(projeto.getGithubRepo()).isEqualTo("dono/app");
    }

    @Test
    void deveDesligarSemRepoSoAtualizandoUpdatedAt() {
        Projeto projeto = novo();

        projeto.desligarRepoGithub(DEPOIS);

        assertThat(projeto.getGithubRepoId()).isNull();
        assertThat(projeto.getGithubRepo()).isNull();
        assertThat(projeto.getUpdatedAt()).isEqualTo(DEPOIS);
    }

    @Test
    void deveSubstituirOsDoisCamposAoTrocarDeRepo() {
        Projeto projeto = novo();
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);

        projeto.ligarRepoGithub(11L, "dono/site", DEPOIS);

        assertThat(projeto.getGithubRepoId()).isEqualTo(11L);
        assertThat(projeto.getGithubRepo()).isEqualTo("dono/site");
    }

    @Test
    void deveDesligarRepoLigado() {
        Projeto projeto = novo();
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);

        projeto.desligarRepoGithub(DEPOIS);

        assertThat(projeto.getGithubRepoId()).isNull();
        assertThat(projeto.getGithubRepo()).isNull();
    }

    @Test
    void deveRecusarNomeSemBarraSemAlterarCampos() {
        Projeto projeto = novo();
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);

        assertThatThrownBy(() -> projeto.ligarRepoGithub(11L, "dono", DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(projeto.getGithubRepoId()).isEqualTo(10L);
        assertThat(projeto.getGithubRepo()).isEqualTo("dono/app");
        assertThat(projeto.getUpdatedAt()).isEqualTo(CRIADO);
    }

    @Test
    void deveRecusarIdNaoPositivo() {
        Projeto projeto = novo();

        assertThatThrownBy(() -> projeto.ligarRepoGithub(0L, "dono/app", DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> projeto.ligarRepoGithub(-5L, "dono/app", DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(projeto.getGithubRepoId()).isNull();
    }

    @Test
    void deveRecusarCaractereForaDoFormatoENulo() {
        Projeto projeto = novo();

        assertThatThrownBy(() -> projeto.ligarRepoGithub(10L, "dono/app com espaço", DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> projeto.ligarRepoGithub(10L, null, DEPOIS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(projeto.getGithubRepo()).isNull();
    }

    // ---------- sincronização automática com o GitHub ----------

    @Test
    void projetoNovoDeveTerAsDuasOpcoesDesligadas() {
        Projeto projeto = novo();

        assertThat(projeto.isGithubCriarTarefaAuto()).isFalse();
        assertThat(projeto.isGithubCriarIssueAuto()).isFalse();
    }

    @Test
    void deveLigarCadaOpcaoIndependentementeComRepoLigado() {
        Projeto projeto = novo();
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);

        projeto.definirSyncGithub(true, false, DEPOIS);

        assertThat(projeto.isGithubCriarTarefaAuto()).isTrue();
        assertThat(projeto.isGithubCriarIssueAuto()).isFalse();
        assertThat(projeto.getUpdatedAt()).isEqualTo(DEPOIS);
    }

    @Test
    void desligarORepoDeveZerarAsDuasOpcoes() {
        Projeto projeto = novo();
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);
        projeto.definirSyncGithub(true, true, CRIADO);

        projeto.desligarRepoGithub(DEPOIS);

        assertThat(projeto.isGithubCriarTarefaAuto()).isFalse();
        assertThat(projeto.isGithubCriarIssueAuto()).isFalse();
    }

    @Test
    void renomearORepoNaoDeveZerarAsOpcoes() {
        Projeto projeto = novo();
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);
        projeto.definirSyncGithub(true, true, CRIADO);

        projeto.ligarRepoGithub(10L, "dono/novo", DEPOIS);

        assertThat(projeto.isGithubCriarTarefaAuto()).isTrue();
        assertThat(projeto.isGithubCriarIssueAuto()).isTrue();
    }

    @Test
    void desligarAsOpcoesSemRepoDeveSerPermitido() {
        Projeto projeto = novo();

        projeto.definirSyncGithub(false, false, DEPOIS);

        assertThat(projeto.getUpdatedAt()).isEqualTo(DEPOIS);
    }

    @Test
    void ligarTarefaAutoSemRepoDeveLancarIllegalStateENaoMudarNada() {
        Projeto projeto = novo();

        assertThatThrownBy(() -> projeto.definirSyncGithub(true, false, DEPOIS))
                .isInstanceOf(IllegalStateException.class);

        assertThat(projeto.isGithubCriarTarefaAuto()).isFalse();
        assertThat(projeto.getUpdatedAt()).isEqualTo(CRIADO);
    }

    @Test
    void ligarIssueAutoSemRepoDeveLancarIllegalStateENaoMudarNada() {
        Projeto projeto = novo();

        assertThatThrownBy(() -> projeto.definirSyncGithub(false, true, DEPOIS))
                .isInstanceOf(IllegalStateException.class);

        assertThat(projeto.isGithubCriarIssueAuto()).isFalse();
    }

    @Test
    void ligarAposDesligarORepoDeveLancarIllegalState() {
        Projeto projeto = novo();
        projeto.ligarRepoGithub(10L, "dono/app", CRIADO);
        projeto.desligarRepoGithub(CRIADO);

        assertThatThrownBy(() -> projeto.definirSyncGithub(true, true, DEPOIS))
                .isInstanceOf(IllegalStateException.class);
    }
}
