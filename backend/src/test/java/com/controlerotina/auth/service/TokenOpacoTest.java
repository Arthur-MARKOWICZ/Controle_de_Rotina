package com.controlerotina.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class TokenOpacoTest {

    @Test
    void deveGerarTokenBase64UrlDe32Bytes() {
        String token = TokenOpaco.gerar();

        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
    }

    @Test
    void deveGerarTokensDistintos() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            tokens.add(TokenOpaco.gerar());
        }

        assertThat(tokens).hasSize(200);
    }

    @Test
    void deveCalcularSha256Conhecido() {
        assertThat(TokenOpaco.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void hashDeveSerDeterministicoEHexDe64Caracteres() {
        assertThat(TokenOpaco.hash("x")).isEqualTo(TokenOpaco.hash("x")).hasSize(64).matches("[0-9a-f]+");
    }

    @Test
    void hashDeTokensDiferentesDeveDiferir() {
        assertThat(TokenOpaco.hash("a")).isNotEqualTo(TokenOpaco.hash("b"));
    }

    @Test
    void hashDeStringVaziaDeveSerOSha256Vazio() {
        assertThat(TokenOpaco.hash(""))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }

    @Test
    void hashDeNuloDeveLancarNullPointer() {
        assertThatThrownBy(() -> TokenOpaco.hash(null)).isInstanceOf(NullPointerException.class);
    }
}
