package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class FiltroPeriodoInvalidoException extends ErrorResponseException {

    public FiltroPeriodoInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Filtro de período inválido");
        getBody().setDetail("Informe um ano entre 2000 e 2100 ou as metas sem data, não os dois.");
    }
}
