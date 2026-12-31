package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** Token de confirmação inexistente, expirado, usado ou invalidado: sempre o mesmo erro. */
public class TokenVerificacaoInvalidoException extends ErrorResponseException {

    public TokenVerificacaoInvalidoException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Link inválido ou expirado");
        getBody().setDetail("O link de confirmação é inválido ou expirou. Peça um novo.");
    }
}
