package com.controlerotina.integracao.github.client;

/** Repositório acessível pela instalação; {@code nome} é o {@code full_name} em minúsculas. */
public record RepoGithub(long id, String nome, boolean privado) {
}
