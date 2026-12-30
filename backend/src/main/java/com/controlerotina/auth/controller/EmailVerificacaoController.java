package com.controlerotina.auth.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.auth.dto.ConfirmarEmailRequest;
import com.controlerotina.auth.service.EmailVerificacaoService;

import jakarta.validation.Valid;

@RestController
public class EmailVerificacaoController {

    private final EmailVerificacaoService service;

    public EmailVerificacaoController(EmailVerificacaoService service) {
        this.service = service;
    }

    /** Pública e por POST: um leitor de links do e-mail não confirma a conta sozinho. */
    @PostMapping("/auth/email/confirmar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmar(@Valid @RequestBody ConfirmarEmailRequest request) {
        service.confirmar(request.token());
    }

    @PostMapping("/me/email/verificacao")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void reenviar(@AuthenticationPrincipal UUID usuarioId) {
        service.reenviar(usuarioId);
    }
}
