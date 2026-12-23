package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

import com.controlerotina.auth.jwt.JwtAuthenticationFilter;

public class AgenteSemPermissaoException extends ErrorResponseException {

    public AgenteSemPermissaoException() {
        super(HttpStatus.FORBIDDEN);
        getBody().setTitle(JwtAuthenticationFilter.TITULO_AGENTE_SEM_PERMISSAO);
        getBody().setDetail("Sessões de agente MCP não alteram a integração GitHub do projeto.");
    }
}
