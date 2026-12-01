package com.controlerotina.integracao.google.client;

/** Resultado da troca do {@code code}. O refresh token é guardado cifrado; o access token só vive em memória. */
public record TokensGoogle(String refreshToken, String accessToken) {

    @Override
    public String toString() {
        return "TokensGoogle[ocultos]";
    }
}
