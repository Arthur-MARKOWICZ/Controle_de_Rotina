package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class LoteMetasEmConflitoException extends ErrorResponseException {

    public LoteMetasEmConflitoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Lote em conflito");
        getBody().setDetail("Parte destas metas já foi salva. Confira a lista de metas antes de tentar de novo.");
    }
}
