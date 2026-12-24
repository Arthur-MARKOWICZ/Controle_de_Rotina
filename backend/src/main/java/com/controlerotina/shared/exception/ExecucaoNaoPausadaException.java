package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class ExecucaoNaoPausadaException extends ErrorResponseException {

    public ExecucaoNaoPausadaException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Execução não está pausada");
        getBody().setDetail("Só é possível retomar o foco de uma execução com pausa em andamento.");
    }
}
