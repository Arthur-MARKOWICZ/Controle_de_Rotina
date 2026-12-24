package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class NotionImportacaoConcorrenteException extends ErrorResponseException {

    public NotionImportacaoConcorrenteException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Importação concorrente do Notion");
        getBody().setDetail("Outra importação gravou as mesmas páginas. Nada foi criado; tente de novo.");
    }
}
