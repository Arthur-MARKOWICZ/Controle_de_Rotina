package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class LoteMetasInvalidoException extends ErrorResponseException {

    public LoteMetasInvalidoException(String detail) {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Lote inválido");
        getBody().setDetail(detail);
    }
}
