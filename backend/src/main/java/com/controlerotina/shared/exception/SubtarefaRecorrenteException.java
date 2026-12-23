package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class SubtarefaRecorrenteException extends ErrorResponseException {

    public SubtarefaRecorrenteException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Subtarefa não pode ser recorrente");
        getBody().setDetail("Configure a repetição na tarefa principal.");
    }
}
