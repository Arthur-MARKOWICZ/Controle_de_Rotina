package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ProximaOcorrenciaInvalidaException extends ErrorResponseException {

    public ProximaOcorrenciaInvalidaException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Próxima ocorrência inválida");
        getBody().setDetail("Só é possível pedir a próxima ocorrência ao cancelar uma tarefa recorrente.");
    }
}
