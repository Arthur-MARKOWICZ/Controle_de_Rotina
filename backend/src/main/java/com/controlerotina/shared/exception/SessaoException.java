package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** Erros da lista e da revogação de sessões web. O título é o identificador estável. */
public class SessaoException extends ErrorResponseException {

    private SessaoException(HttpStatus status, String titulo, String detalhe) {
        super(status);
        getBody().setTitle(titulo);
        getBody().setDetail(detalhe);
    }

    public static SessaoException naoEncontrada() {
        return new SessaoException(HttpStatus.NOT_FOUND, "Sessão não encontrada", "Sessão inexistente.");
    }

    public static SessaoException atualNaoIdentificada() {
        return new SessaoException(
                HttpStatus.CONFLICT,
                "Sessão atual não identificada",
                "Não foi possível identificar a sessão atual. Nenhuma sessão foi encerrada.");
    }
}
