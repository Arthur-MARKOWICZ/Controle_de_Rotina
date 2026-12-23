package com.controlerotina.integracao.google.controller;

import java.time.LocalTime;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.integracao.google.dto.ConfirmarConexaoGoogleRequest;
import com.controlerotina.integracao.google.dto.JanelaOcupacaoRequest;
import com.controlerotina.integracao.google.dto.StatusIntegracaoGoogleResponse;
import com.controlerotina.integracao.google.dto.UrlConsentimentoGoogleResponse;
import com.controlerotina.integracao.google.service.IntegracaoGoogleService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/integracoes/google")
public class IntegracaoGoogleController {

    private final IntegracaoGoogleService service;

    public IntegracaoGoogleController(IntegracaoGoogleService service) {
        this.service = service;
    }

    @GetMapping
    public StatusIntegracaoGoogleResponse status(@AuthenticationPrincipal UUID usuarioId) {
        return service.status(usuarioId);
    }

    @GetMapping("/instalar")
    public UrlConsentimentoGoogleResponse instalar(
            @AuthenticationPrincipal UUID usuarioId,
            @RequestParam(defaultValue = "false") boolean ocupacao
    ) {
        return service.urlConsentimento(usuarioId, ocupacao);
    }

    @PutMapping("/ocupacao")
    public StatusIntegracaoGoogleResponse ativarOcupacao(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody JanelaOcupacaoRequest request
    ) {
        return service.ativarOcupacao(usuarioId, LocalTime.parse(request.inicio()), LocalTime.parse(request.fim()));
    }

    @DeleteMapping("/ocupacao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desativarOcupacao(@AuthenticationPrincipal UUID usuarioId) {
        service.desativarOcupacao(usuarioId);
    }

    @PostMapping("/conexoes")
    @ResponseStatus(HttpStatus.CREATED)
    public StatusIntegracaoGoogleResponse confirmar(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody ConfirmarConexaoGoogleRequest request
    ) {
        return service.confirmar(usuarioId, request.code(), request.state());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desconectar(@AuthenticationPrincipal UUID usuarioId) {
        service.desconectar(usuarioId);
    }
}
