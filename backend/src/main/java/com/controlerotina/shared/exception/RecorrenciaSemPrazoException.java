package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class RecorrenciaSemPrazoException extends ErrorResponseException {

    public RecorrenciaSemPrazoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Recorrência exige prazo");
        getBody().setDetail("Defina um prazo para repetir a tarefa.");
    }
}
