package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class PeriodoInvalidoException extends ErrorResponseException {

    public PeriodoInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Período inválido");
        getBody().setDetail("O início não pode ser depois do prazo.");
    }
}
