package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** O GitHub recusou (403) uma chamada feita com o token da instalação: em geral, o App sem a permissão Issues. */
public class PermissaoGithubAusenteException extends ErrorResponseException {

    public PermissaoGithubAusenteException() {
        this(HttpStatus.BAD_GATEWAY);
    }

    private PermissaoGithubAusenteException(HttpStatus status) {
        super(status);
        getBody().setTitle("Permissão do GitHub ausente");
        getBody().setDetail("O GitHub recusou o pedido. Aceite a permissão Issues do App no GitHub "
                + "(Settings → Applications → Installed GitHub Apps) e tente de novo.");
    }

    /** Ao ligar a criação automática: a instalação não tem Issues read & write. Conserto do usuário, então 422. */
    public static PermissaoGithubAusenteException aoLigar() {
        return new PermissaoGithubAusenteException(HttpStatus.UNPROCESSABLE_CONTENT);
    }
}
