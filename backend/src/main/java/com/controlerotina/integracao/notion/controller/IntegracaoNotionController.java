package com.controlerotina.integracao.notion.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.integracao.notion.dto.BaseNotionResponse;
import com.controlerotina.integracao.notion.dto.ColunasNotionResponse;
import com.controlerotina.integracao.notion.dto.ConectarNotionRequest;
import com.controlerotina.integracao.notion.dto.PedidoImportacaoNotionRequest;
import com.controlerotina.integracao.notion.dto.PreviaNotionResponse;
import com.controlerotina.integracao.notion.dto.ResultadoImportacaoNotionResponse;
import com.controlerotina.integracao.notion.dto.StatusIntegracaoNotionResponse;
import com.controlerotina.integracao.notion.service.IntegracaoNotionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/integracoes/notion")
public class IntegracaoNotionController {

    private final IntegracaoNotionService service;

    public IntegracaoNotionController(IntegracaoNotionService service) {
        this.service = service;
    }

    @GetMapping
    public StatusIntegracaoNotionResponse status(@AuthenticationPrincipal UUID usuarioId) {
        return service.status(usuarioId);
    }

    @PutMapping
    public StatusIntegracaoNotionResponse conectar(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody ConectarNotionRequest request
    ) {
        return service.conectar(usuarioId, request.token());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desconectar(@AuthenticationPrincipal UUID usuarioId) {
        service.desconectar(usuarioId);
    }

    @GetMapping("/bases")
    public List<BaseNotionResponse> bases(@AuthenticationPrincipal UUID usuarioId) {
        return service.bases(usuarioId);
    }

    @GetMapping("/bases/{baseId}/colunas")
    public ColunasNotionResponse colunas(@AuthenticationPrincipal UUID usuarioId, @PathVariable String baseId) {
        return service.colunas(usuarioId, baseId);
    }

    @PostMapping("/previa")
    public PreviaNotionResponse previa(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody PedidoImportacaoNotionRequest request
    ) {
        return service.previa(usuarioId, request);
    }

    @PostMapping("/importacoes")
    @ResponseStatus(HttpStatus.CREATED)
    public ResultadoImportacaoNotionResponse importar(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody PedidoImportacaoNotionRequest request
    ) {
        return service.importar(usuarioId, request);
    }
}
