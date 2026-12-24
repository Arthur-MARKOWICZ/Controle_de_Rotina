package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class JanelaHorarioInvalidaException extends ErrorResponseException {

    public JanelaHorarioInvalidaException(String detalhe) {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Janela de horário inválida");
        getBody().setDetail(detalhe);
    }
}
