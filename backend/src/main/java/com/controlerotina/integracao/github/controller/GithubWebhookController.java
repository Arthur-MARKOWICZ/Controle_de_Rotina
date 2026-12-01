package com.controlerotina.integracao.github.controller;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.integracao.github.service.GithubWebhookService;

/**
 * Endpoint público do webhook do GitHub App. Autenticação via HMAC ({@code X-Hub-Signature-256}),
 * não via JWT — por isso fica fora do {@link IntegracaoGithubController}.
 */
@RestController
@RequestMapping("/integracoes/github")
public class GithubWebhookController {

    private final GithubWebhookService service;

    public GithubWebhookController(GithubWebhookService service) {
        this.service = service;
    }

    @PostMapping("/webhook")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receber(
            @RequestBody byte[] corpo,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) @Nullable String assinatura,
            @RequestHeader(value = "X-GitHub-Delivery", required = false) @Nullable String deliveryId,
            @RequestHeader(value = "X-GitHub-Event", required = false) @Nullable String evento
    ) {
        service.receber(corpo, assinatura, deliveryId, evento);
    }
}
