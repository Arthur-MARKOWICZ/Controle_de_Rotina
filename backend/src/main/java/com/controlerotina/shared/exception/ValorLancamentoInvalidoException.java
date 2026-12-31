package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ValorLancamentoInvalidoException extends ErrorResponseException {

    public ValorLancamentoInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Valor inválido");
        getBody().setDetail("Informe um número inteiro de 1 a 10000000.");
    }
}
