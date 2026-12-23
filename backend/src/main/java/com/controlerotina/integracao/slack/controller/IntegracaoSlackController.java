package com.controlerotina.integracao.slack.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.integracao.slack.dto.ConfirmarConexaoSlackRequest;
import com.controlerotina.integracao.slack.dto.DestinoSlackRequest;
import com.controlerotina.integracao.slack.dto.StatusIntegracaoSlackResponse;
import com.controlerotina.integracao.slack.dto.UrlAutorizacaoSlackResponse;
import com.controlerotina.integracao.slack.service.IntegracaoSlackService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/integracoes/slack")
public class IntegracaoSlackController {

    private final IntegracaoSlackService service;

    public IntegracaoSlackController(IntegracaoSlackService service) {
        this.service = service;
    }

    @GetMapping
    public StatusIntegracaoSlackResponse status(@AuthenticationPrincipal UUID usuarioId) {
        return service.status(usuarioId);
    }

    @GetMapping("/instalar")
    public UrlAutorizacaoSlackResponse instalar(@AuthenticationPrincipal UUID usuarioId) {
        return service.urlAutorizacao(usuarioId);
    }

    @PostMapping("/conexoes")
    @ResponseStatus(HttpStatus.CREATED)
    public StatusIntegracaoSlackResponse confirmar(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody ConfirmarConexaoSlackRequest request
    ) {
        return service.confirmar(usuarioId, request.code(), request.state());
    }

    @PutMapping("/destino")
    public StatusIntegracaoSlackResponse destino(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody DestinoSlackRequest request
    ) {
        return service.salvarDestino(usuarioId, request.canal());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desconectar(@AuthenticationPrincipal UUID usuarioId) {
        service.desconectar(usuarioId);
    }
}
