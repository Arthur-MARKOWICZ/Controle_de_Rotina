package com.controlerotina.tarefa.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class VinculoIssueGithubTest {

    private static final String URL = "https://github.com/dono/app/issues/42";
    private static final long ISSUE_ID = 9_001L;

    @Test
    void deveValidarEGravarOsQuatroCampos() {
        VinculoIssueGithub vinculo = VinculoIssueGithub.validar("dono/app", 42, URL, ISSUE_ID);

        assertThat(vinculo).isEqualTo(new VinculoIssueGithub("dono/app", 42, URL, ISSUE_ID));
    }

    @Test
    void deveNormalizarORepoParaMinusculas() {
        VinculoIssueGithub vinculo = VinculoIssueGithub.validar("Dono/App", 42, URL, ISSUE_ID);

        assertThat(vinculo.repo()).isEqualTo("dono/app");
        assertThat(vinculo.issueId()).isEqualTo(ISSUE_ID);
    }

    @Test
    void deveAceitarNumeroUm() {
        assertThat(VinculoIssueGithub.validar("dono/app", 1, URL, ISSUE_ID).numero()).isEqualTo(1);
    }

    @Test
    void deveAceitarUrlDoGithubSemConferirOCaminho() {
        String outra = "https://github.com/dono/outro/issues/7";

        assertThat(VinculoIssueGithub.validar("dono/app", 42, outra, ISSUE_ID).url()).isEqualTo(outra);
    }

    @Test
    void deveRecusarIssueIdMenorOuIgualAZero() {
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", 42, URL, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id");
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", 42, URL, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id");
    }

    @Test
    void deveRecusarRepoSemBarraOuNulo() {
        assertThatThrownBy(() -> VinculoIssueGithub.validar("donoapp", 42, URL, ISSUE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Repositório");
        assertThatThrownBy(() -> VinculoIssueGithub.validar(null, 42, URL, ISSUE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Repositório");
    }

    @Test
    void deveRecusarNumeroMenorOuIgualAZero() {
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", 0, URL, ISSUE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Número");
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", -3, URL, ISSUE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Número");
    }

    @Test
    void deveRecusarUrlForaDoGithub() {
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", 42, "http://github.com/dono/app/issues/42", ISSUE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("URL");
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", 42, "https://evil.example/dono/app/issues/42", ISSUE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("URL");
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", 42, null, ISSUE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("URL");
    }
}
