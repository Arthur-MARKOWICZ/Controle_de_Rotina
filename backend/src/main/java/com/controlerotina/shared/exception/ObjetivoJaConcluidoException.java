package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ObjetivoJaConcluidoException extends ErrorResponseException {

    public ObjetivoJaConcluidoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Meta já concluída");
        getBody().setDetail("A meta informada já está concluída.");
    }
}
