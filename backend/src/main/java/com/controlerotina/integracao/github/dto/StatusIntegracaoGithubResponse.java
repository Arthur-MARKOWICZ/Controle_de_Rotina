package com.controlerotina.integracao.github.dto;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.controlerotina.integracao.github.entity.GithubInstalacao;

/** Status da conexão com o GitHub. Nunca expõe o {@code installationId}. */
public record StatusIntegracaoGithubResponse(
        boolean disponivel,
        boolean conectado,
        @Nullable String conta,
        @Nullable Instant conectadoEm
) {

    public static StatusIntegracaoGithubResponse de(boolean disponivel, @Nullable GithubInstalacao instalacao) {
        if (instalacao == null) {
            return new StatusIntegracaoGithubResponse(disponivel, false, null, null);
        }
        return new StatusIntegracaoGithubResponse(disponivel, true, instalacao.getConta(), instalacao.getCreatedAt());
    }
}
