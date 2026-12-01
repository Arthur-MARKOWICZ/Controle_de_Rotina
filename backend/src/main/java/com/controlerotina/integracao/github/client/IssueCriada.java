package com.controlerotina.integracao.github.client;

/** Issue recém-criada no GitHub: id global, número e {@code html_url}. */
public record IssueCriada(long id, int numero, String url) {
}
