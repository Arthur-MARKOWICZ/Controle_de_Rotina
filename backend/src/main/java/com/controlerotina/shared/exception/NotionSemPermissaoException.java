package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionSemPermissaoException extends ErrorResponseException {

    public NotionSemPermissaoException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT);
        getBody().setTitle("Integração do Notion sem permissão de leitura");
        getBody().setDetail("Ative a leitura de conteúdo nas permissões da integração no Notion.");
    }
}
