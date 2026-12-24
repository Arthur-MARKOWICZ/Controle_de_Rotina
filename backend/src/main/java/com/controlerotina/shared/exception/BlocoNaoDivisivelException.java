package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class BlocoNaoDivisivelException extends ErrorResponseException {

    public BlocoNaoDivisivelException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Bloco não pode ser dividido");
        getBody().setDetail("Só um bloco de tarefa fora da janela, com espaço livre em partes de 30 minutos.");
    }
}
