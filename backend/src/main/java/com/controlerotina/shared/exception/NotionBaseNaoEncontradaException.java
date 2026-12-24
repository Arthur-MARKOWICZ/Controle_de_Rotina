package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionBaseNaoEncontradaException extends ErrorResponseException {

    public NotionBaseNaoEncontradaException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
        getBody().setTitle("Base não encontrada no Notion");
        getBody().setDetail("A base não existe ou não foi compartilhada com a integração.");
    }
}
