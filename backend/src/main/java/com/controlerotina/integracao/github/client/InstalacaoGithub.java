package com.controlerotina.integracao.github.client;

import org.jspecify.annotations.Nullable;

/**
 * Instalação do App no GitHub, como devolvida por {@code GET /app/installations/{id}}.
 * {@code issuesEscrita}: a instalação tem {@code permissions.issues = write}. {@code htmlUrl} e
 * {@code tipoConta} ({@code account.type}) podem faltar na resposta.
 */
public record InstalacaoGithub(
        long id, String contaLogin, boolean issuesEscrita, @Nullable String htmlUrl, @Nullable String tipoConta) {
}
