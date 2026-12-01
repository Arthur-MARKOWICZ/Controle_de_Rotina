package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class TipoHabitoImutavelException extends ErrorResponseException {

    public TipoHabitoImutavelException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Tipo do hábito não pode mudar");
        getBody().setDetail("O tipo do hábito é definido na criação e não pode ser alterado.");
    }
}
