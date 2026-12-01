package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class GoogleAcessoRevogadoException extends ErrorResponseException {

    public GoogleAcessoRevogadoException() {
        super(HttpStatus.BAD_GATEWAY);
        getBody().setTitle("Acesso ao Google revogado");
        getBody().setDetail("O acesso ao Google foi revogado. Conecte o Google Calendar de novo.");
    }
}
