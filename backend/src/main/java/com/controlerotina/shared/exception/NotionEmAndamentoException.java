package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionEmAndamentoException extends ErrorResponseException {

    public NotionEmAndamentoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Importação do Notion em andamento");
        getBody().setDetail("Já há uma prévia ou importação do Notion em andamento. Aguarde e tente de novo.");
    }
}
