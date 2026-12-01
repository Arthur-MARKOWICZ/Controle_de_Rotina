package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class CodigoAutorizacaoInvalidoException extends ErrorResponseException {

    public CodigoAutorizacaoInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Código de autorização inválido");
        getBody().setDetail("O Google recusou o código de autorização. Tente conectar de novo.");
    }
}
