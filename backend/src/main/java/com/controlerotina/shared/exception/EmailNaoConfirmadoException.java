package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class EmailNaoConfirmadoException extends ErrorResponseException {

    public EmailNaoConfirmadoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("E-mail não confirmado");
        getBody().setDetail("Confirme o seu e-mail para ligar o resumo diário.");
    }
}
