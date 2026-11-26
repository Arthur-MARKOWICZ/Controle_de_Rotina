package com.controlerotina.shared.exception;

import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/**
 * Repo já ligado a outro projeto do usuário. {@code projetoId} vem quando o service detectou o conflito;
 * quando vem da constraint {@code uk_projeto_github_repo} (corrida), fica ausente.
 */
public class RepositorioJaLigadoException extends ErrorResponseException {

    public RepositorioJaLigadoException(@Nullable UUID projetoId) {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Repositório já ligado a outro projeto");
        getBody().setDetail("Este repositório já está ligado a outro projeto seu. Desligue-o lá antes.");
        if (projetoId != null) {
            getBody().setProperty("projetoId", projetoId);
        }
    }
}
