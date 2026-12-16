package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** Token inexistente, expirado, usado ou invalidado: sempre o mesmo erro, sem revelar o motivo. */
public class TokenRedefinicaoInvalidoException extends ErrorResponseException {

    public TokenRedefinicaoInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Link inválido ou expirado");
        getBody().setDetail("O link de redefinição é inválido ou expirou. Peça um novo.");
    }
}
