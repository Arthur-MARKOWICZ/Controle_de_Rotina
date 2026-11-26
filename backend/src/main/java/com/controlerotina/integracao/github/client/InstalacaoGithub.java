package com.controlerotina.integracao.github.client;

/** Instalação do App no GitHub, como devolvida por {@code GET /app/installations/{id}}. */
public record InstalacaoGithub(long id, String contaLogin) {
}
