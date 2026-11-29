package com.controlerotina.integracao.github.dto;

import com.controlerotina.integracao.github.client.RepoGithub;

/** Repositório acessível pela instalação; {@code nome} é {@code dono/repo} em minúsculas. */
public record RepositorioGithubResponse(long id, String nome, boolean privado) {

    public static RepositorioGithubResponse de(RepoGithub repo) {
        return new RepositorioGithubResponse(repo.id(), repo.nome(), repo.privado());
    }
}
