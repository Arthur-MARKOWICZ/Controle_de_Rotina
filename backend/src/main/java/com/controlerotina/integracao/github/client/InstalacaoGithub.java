package com.controlerotina.integracao.github.client;

/**
 * Instalação do App no GitHub, como devolvida por {@code GET /app/installations/{id}}.
 * {@code issuesEscrita}: a instalação tem {@code permissions.issues = write}.
 */
public record InstalacaoGithub(long id, String contaLogin, boolean issuesEscrita) {
}
