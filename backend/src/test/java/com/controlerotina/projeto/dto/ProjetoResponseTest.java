package com.controlerotina.projeto.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;

class ProjetoResponseTest {

    @Test
    void semVinculoDeObjetivoDevolveListaVazia() {
        ProjetoResponse response = ProjetoResponse.from(projeto());

        assertThat(response.objetivos()).isEmpty();
    }

    @Test
    void objetivosNulosDevemVirarListaVazia() {
        ProjetoResponse response = ProjetoResponse.from(
                projeto(), List.of(), null, List.of(), false, null);

        assertThat(response.objetivos()).isEmpty();
    }

    @Test
    void projetoComRepoDeveExporIdENome() {
        Projeto projeto = projeto();
        projeto.ligarRepoGithub(10L, "dono/app", Instant.parse("2026-11-26T12:00:00Z"));

        ProjetoResponse response = ProjetoResponse.from(projeto);

        assertThat(response.githubRepoId()).isEqualTo(10L);
        assertThat(response.githubRepo()).isEqualTo("dono/app");
    }

    @Test
    void projetoSemRepoDeveTrazerCamposNulos() {
        ProjetoResponse response = ProjetoResponse.from(projeto());

        assertThat(response.githubRepoId()).isNull();
        assertThat(response.githubRepo()).isNull();
    }

    private static Projeto projeto() {
        Instant agora = Instant.parse("2026-11-12T12:00:00Z");
        return new Projeto(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Casa",
                null,
                StatusProjeto.ATIVO,
                agora,
                agora
        );
    }
}
