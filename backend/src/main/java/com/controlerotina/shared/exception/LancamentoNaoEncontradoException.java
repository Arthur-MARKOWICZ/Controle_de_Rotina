package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class LancamentoNaoEncontradoException extends ErrorResponseException {

    public LancamentoNaoEncontradoException() {
        super(HttpStatus.NOT_FOUND);
        getBody().setTitle("Lançamento não encontrado");
        getBody().setDetail("Lançamento inexistente nesta meta.");
    }
}
