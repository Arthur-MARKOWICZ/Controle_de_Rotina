package com.controlerotina.integracao.google.client;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Resultado da troca do {@code code}. O refresh token é guardado cifrado; o access token só vive em memória.
 * {@code scope} é o que o Google de fato concedeu (o usuário pode desmarcar no consentimento).
 */
public record TokensGoogle(String refreshToken, String accessToken, @Nullable String scope) {

    public boolean concedeu(String escopo) {
        return scope != null && List.of(scope.split(" ")).contains(escopo);
    }

    @Override
    public String toString() {
        return "TokensGoogle[ocultos]";
    }
}
