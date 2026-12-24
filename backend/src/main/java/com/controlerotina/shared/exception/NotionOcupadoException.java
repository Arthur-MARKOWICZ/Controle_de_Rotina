package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionOcupadoException extends ErrorResponseException {

    public NotionOcupadoException() {
        super(HttpStatus.TOO_MANY_REQUESTS);
        getBody().setTitle("Notion ocupado");
        getBody().setDetail("O Notion limitou as requisições. Tente novamente em instantes.");
    }
}
