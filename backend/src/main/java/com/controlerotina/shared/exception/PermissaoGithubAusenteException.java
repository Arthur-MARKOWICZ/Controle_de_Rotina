package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** O GitHub recusou (403) uma chamada feita com o token da instalação: em geral, o App sem a permissão Issues. */
public class PermissaoGithubAusenteException extends ErrorResponseException {

    public PermissaoGithubAusenteException() {
        super(HttpStatus.BAD_GATEWAY);
        getBody().setTitle("Permissão do GitHub ausente");
        getBody().setDetail("O GitHub recusou o pedido. Aceite a permissão Issues do App no GitHub "
                + "(Settings → Applications → Installed GitHub Apps) e tente de novo.");
    }
}
