package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class DataLancamentoInvalidaException extends ErrorResponseException {

    public DataLancamentoInvalidaException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Data inválida");
        getBody().setDetail("A data não pode ser futura nem ficar fora do período da meta.");
    }
}
