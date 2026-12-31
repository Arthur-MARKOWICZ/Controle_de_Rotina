package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ObjetivoJaAtivoException extends ErrorResponseException {

    public ObjetivoJaAtivoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Meta já ativa");
        getBody().setDetail("A meta informada já está ativa.");
    }
}
