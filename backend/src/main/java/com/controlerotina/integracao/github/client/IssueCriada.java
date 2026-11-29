package com.controlerotina.integracao.github.client;

/** Issue recém-criada no GitHub: número e {@code html_url}. */
public record IssueCriada(int numero, String url) {
}
