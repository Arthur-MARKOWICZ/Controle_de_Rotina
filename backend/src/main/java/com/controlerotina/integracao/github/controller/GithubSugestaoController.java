package com.controlerotina.integracao.github.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.integracao.github.dto.AceitarSugestaoRequest;
import com.controlerotina.integracao.github.dto.GithubSugestaoResponse;
import com.controlerotina.integracao.github.service.GithubSugestaoService;
import com.controlerotina.tarefa.dto.TarefaResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/integracoes/github/sugestoes")
public class GithubSugestaoController {

    private final GithubSugestaoService service;

    public GithubSugestaoController(GithubSugestaoService service) {
        this.service = service;
    }

    @GetMapping
    public List<GithubSugestaoResponse> listar(
            @AuthenticationPrincipal UUID usuarioId,
            @RequestParam(required = false) UUID projetoId
    ) {
        return service.listar(usuarioId, projetoId);
    }

    @PostMapping("/{id}/aceitar")
    @ResponseStatus(HttpStatus.CREATED)
    public TarefaResponse aceitar(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) AceitarSugestaoRequest request
    ) {
        return service.aceitar(usuarioId, id, request);
    }

    @PostMapping("/{id}/descartar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void descartar(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID id
    ) {
        service.descartar(usuarioId, id);
    }
}
