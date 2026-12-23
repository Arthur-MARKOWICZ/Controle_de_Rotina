package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class SlackAcessoRevogadoException extends ErrorResponseException {

    public SlackAcessoRevogadoException() {
        super(HttpStatus.BAD_GATEWAY);
        getBody().setTitle("Acesso ao Slack revogado");
        getBody().setDetail("O Slack não reconhece mais o acesso. Reconecte a conta.");
    }
}
