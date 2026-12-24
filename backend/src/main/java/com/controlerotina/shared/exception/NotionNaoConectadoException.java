package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionNaoConectadoException extends ErrorResponseException {

    public NotionNaoConectadoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Notion não conectado");
        getBody().setDetail("Este usuário não tem o Notion conectado.");
    }
}
