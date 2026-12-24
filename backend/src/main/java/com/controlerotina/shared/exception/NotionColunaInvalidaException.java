package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionColunaInvalidaException extends ErrorResponseException {

    public NotionColunaInvalidaException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
        getBody().setTitle("Coluna inválida");
        getBody().setDetail("Uma coluna escolhida não existe mais na base ou mudou de tipo. Escolha a base de novo.");
    }
}
