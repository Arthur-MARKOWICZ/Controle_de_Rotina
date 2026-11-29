package com.controlerotina.tarefa.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class VinculoIssueGithubTest {

    private static final String URL = "https://github.com/dono/app/issues/42";

    @Test
    void deveNormalizarORepoParaMinusculas() {
        VinculoIssueGithub vinculo = VinculoIssueGithub.validar("Dono/App", 42, URL);

        assertThat(vinculo).isEqualTo(new VinculoIssueGithub("dono/app", 42, URL));
    }

    @Test
    void deveAparEspacosDoRepo() {
        assertThat(VinculoIssueGithub.validar("  dono/app ", 42, URL).repo()).isEqualTo("dono/app");
    }

    @Test
    void deveAceitarNumeroUm() {
        assertThat(VinculoIssueGithub.validar("dono/app", 1, URL).numero()).isEqualTo(1);
    }

    @Test
    void deveAceitarUrlDoGithubSemConferirOCaminho() {
        String outra = "https://github.com/dono/outro/issues/7";

        assertThat(VinculoIssueGithub.validar("dono/app", 42, outra).url()).isEqualTo(outra);
    }

    @Test
    void deveRecusarRepoSemBarra() {
        assertThatThrownBy(() -> VinculoIssueGithub.validar("donoapp", 42, URL))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Repositório");
    }

    @Test
    void deveRecusarNumeroZero() {
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", 0, URL))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Número");
    }

    @Test
    void deveRecusarUrlHttp() {
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", 42, "http://github.com/dono/app/issues/42"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("URL");
    }

    @Test
    void deveRecusarUrlDeOutroHost() {
        assertThatThrownBy(() -> VinculoIssueGithub.validar("dono/app", 42, "https://evil.example/dono/app/issues/42"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveRecusarRepoNulo() {
        assertThatThrownBy(() -> VinculoIssueGithub.validar(null, 42, URL))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
