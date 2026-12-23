package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class SlackCodigoInvalidoException extends ErrorResponseException {

    public SlackCodigoInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Código de autorização inválido");
        getBody().setDetail("O Slack recusou a autorização. Tente conectar de novo.");
    }
}
