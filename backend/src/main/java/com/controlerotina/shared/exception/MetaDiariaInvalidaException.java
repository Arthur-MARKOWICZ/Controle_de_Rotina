package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class MetaDiariaInvalidaException extends ErrorResponseException {

    public static final int META_MAXIMA = 100_000;

    public MetaDiariaInvalidaException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Meta diária inválida");
        getBody().setDetail("Informe uma meta entre 1 e " + META_MAXIMA + ".");
        getBody().setProperty("metaMaxima", META_MAXIMA);
    }
}
