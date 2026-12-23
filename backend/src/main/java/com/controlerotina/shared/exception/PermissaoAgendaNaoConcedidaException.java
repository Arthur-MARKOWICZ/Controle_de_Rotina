package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class PermissaoAgendaNaoConcedidaException extends ErrorResponseException {

    public PermissaoAgendaNaoConcedidaException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Permissão de agenda não concedida");
        getBody().setDetail("Autorize a leitura da agenda do Google antes de ativar o desconto.");
    }
}
