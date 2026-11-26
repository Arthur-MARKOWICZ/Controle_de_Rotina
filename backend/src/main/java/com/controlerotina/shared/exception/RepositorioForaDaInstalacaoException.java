package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class RepositorioForaDaInstalacaoException extends ErrorResponseException {

    public RepositorioForaDaInstalacaoException(long githubRepoId) {
        super(HttpStatus.FORBIDDEN);
        getBody().setTitle("Repositório fora da instalação");
        getBody().setDetail("O GitHub App não tem acesso a este repositório na sua conta.");
        getBody().setProperty("githubRepoId", githubRepoId);
    }
}
