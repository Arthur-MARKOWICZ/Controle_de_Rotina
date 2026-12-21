package com.controlerotina.integracao.github.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.integracao.github.dto.ConfirmarInstalacaoGithubRequest;
import com.controlerotina.integracao.github.dto.RepositorioGithubResponse;
import com.controlerotina.integracao.github.dto.StatusIntegracaoGithubResponse;
import com.controlerotina.integracao.github.dto.UrlGerenciarGithubResponse;
import com.controlerotina.integracao.github.dto.UrlInstalacaoGithubResponse;
import com.controlerotina.integracao.github.service.IntegracaoGithubService;
import com.controlerotina.integracao.github.service.RepositorioGithubService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/integracoes/github")
public class IntegracaoGithubController {

    private final IntegracaoGithubService service;
    private final RepositorioGithubService repositorioService;

    public IntegracaoGithubController(IntegracaoGithubService service, RepositorioGithubService repositorioService) {
        this.service = service;
        this.repositorioService = repositorioService;
    }

    @GetMapping
    public StatusIntegracaoGithubResponse status(@AuthenticationPrincipal UUID usuarioId) {
        return service.status(usuarioId);
    }

    @GetMapping("/instalar")
    public UrlInstalacaoGithubResponse instalar(@AuthenticationPrincipal UUID usuarioId) {
        return service.urlInstalacao(usuarioId);
    }

    @GetMapping("/gerenciar")
    public UrlGerenciarGithubResponse gerenciar(@AuthenticationPrincipal UUID usuarioId) {
        return service.urlGerenciar(usuarioId);
    }

    @GetMapping("/repositorios")
    public List<RepositorioGithubResponse> repositorios(@AuthenticationPrincipal UUID usuarioId) {
        return repositorioService.listar(usuarioId).stream().map(RepositorioGithubResponse::de).toList();
    }

    @PostMapping("/instalacoes")
    public StatusIntegracaoGithubResponse confirmar(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody ConfirmarInstalacaoGithubRequest request
    ) {
        return service.confirmar(usuarioId, request.installationId(), request.state());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desconectar(@AuthenticationPrincipal UUID usuarioId) {
        service.desconectar(usuarioId);
    }
}
