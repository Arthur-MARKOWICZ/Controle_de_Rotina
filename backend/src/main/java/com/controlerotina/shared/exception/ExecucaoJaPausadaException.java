package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ExecucaoJaPausadaException extends ErrorResponseException {

    public ExecucaoJaPausadaException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Execução já pausada");
        getBody().setDetail("Esta execução já possui uma pausa em andamento.");
    }
}
