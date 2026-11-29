package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** A tarefa não tem projeto, ou o projeto está arquivado ou sem repositório do GitHub ligado. */
public class ProjetoSemRepoGithubException extends ErrorResponseException {

    public ProjetoSemRepoGithubException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
        getBody().setTitle("Projeto sem repositório do GitHub");
        getBody().setDetail("Para criar uma issue, a tarefa precisa estar num projeto ativo ligado a um repositório do GitHub.");
    }
}
