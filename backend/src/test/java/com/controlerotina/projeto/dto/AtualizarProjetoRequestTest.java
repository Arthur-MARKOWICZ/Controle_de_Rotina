package com.controlerotina.projeto.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

class AtualizarProjetoRequestTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final UUID OBJETIVO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Test
    void objetivoIdsAusenteNaoMarcaPresente() {
        AtualizarProjetoRequest request = ler("{\"nome\":\"Novo\"}");

        assertThat(request.objetivoIdsPresente()).isFalse();
        assertThat(request.objetivoIds()).isNull();
    }

    @Test
    void objetivoIdsVazioMarcaPresenteComListaVazia() {
        AtualizarProjetoRequest request = ler("{\"objetivoIds\":[]}");

        assertThat(request.objetivoIdsPresente()).isTrue();
        assertThat(request.objetivoIds()).isEmpty();
    }

    @Test
    void objetivoIdsNuloMarcaPresenteComListaVazia() {
        AtualizarProjetoRequest request = ler("{\"objetivoIds\":null}");

        assertThat(request.objetivoIdsPresente()).isTrue();
        assertThat(request.objetivoIds()).isEmpty();
    }

    @Test
    void objetivoIdsComUuidsPreservaOrdem() {
        UUID outro = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        AtualizarProjetoRequest request = ler(
                "{\"objetivoIds\":[\"" + OBJETIVO + "\",\"" + outro + "\"]}");

        assertThat(request.objetivoIdsPresente()).isTrue();
        assertThat(request.objetivoIds()).containsExactly(OBJETIVO, outro);
    }

    @Test
    void githubRepoIdAusenteNaoMarcaPresente() {
        AtualizarProjetoRequest request = ler("{\"nome\":\"Novo\"}");

        assertThat(request.githubRepoIdPresente()).isFalse();
        assertThat(request.githubRepoId()).isNull();
    }

    @Test
    void githubRepoIdNuloMarcaPresenteParaDesligar() {
        AtualizarProjetoRequest request = ler("{\"githubRepoId\":null}");

        assertThat(request.githubRepoIdPresente()).isTrue();
        assertThat(request.githubRepoId()).isNull();
    }

    @Test
    void githubRepoIdNumericoMarcaPresenteComValor() {
        AtualizarProjetoRequest request = ler("{\"githubRepoId\":1234567890123}");

        assertThat(request.githubRepoIdPresente()).isTrue();
        assertThat(request.githubRepoId()).isEqualTo(1234567890123L);
    }

    @Test
    void githubRepoIdNaoNumericoDeveFalharNaLeitura() {
        assertThatThrownBy(() -> ler("{\"githubRepoId\":\"dono/app\"}")).isInstanceOf(JacksonException.class);
        assertThatThrownBy(() -> ler("{\"githubRepoId\":1.5}")).isInstanceOf(JacksonException.class);
    }

    private static AtualizarProjetoRequest ler(String json) {
        return JSON.readValue(json, AtualizarProjetoRequest.class);
    }
}
