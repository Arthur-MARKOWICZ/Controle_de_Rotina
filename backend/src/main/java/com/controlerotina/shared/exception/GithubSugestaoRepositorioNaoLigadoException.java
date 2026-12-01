package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** Aceite bloqueado porque o projeto da sugestão não tem mais repositório GitHub ligado. */
public class GithubSugestaoRepositorioNaoLigadoException extends ErrorResponseException {

    public GithubSugestaoRepositorioNaoLigadoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Repositório não ligado");
        getBody().setDetail("O projeto da sugestão não está ligado a um repositório do GitHub.");
    }
}
