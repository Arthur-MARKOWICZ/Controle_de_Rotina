package com.controlerotina.objetivo.controller;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.objetivo.dto.AtualizarLancamentoRequest;
import com.controlerotina.objetivo.dto.CriarLancamentoRequest;
import com.controlerotina.objetivo.dto.LancamentoResponse;
import com.controlerotina.objetivo.service.ObjetivoLancamentoService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/objetivos/{objetivoId}/lancamentos")
public class ObjetivoLancamentoController {

    private static final int SIZE_MAX = 100;

    private final ObjetivoLancamentoService lancamentoService;

    public ObjetivoLancamentoController(ObjetivoLancamentoService lancamentoService) {
        this.lancamentoService = lancamentoService;
    }

    @GetMapping
    public PagedModel<LancamentoResponse> listar(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID objetivoId,
            Pageable pageable
    ) {
        return new PagedModel<>(lancamentoService.listar(
                usuarioId, objetivoId, pageable.getPageNumber(), Math.min(pageable.getPageSize(), SIZE_MAX)));
    }

    /** 201 ao criar; 200 quando o id já existe nesta meta. */
    @PostMapping
    public ResponseEntity<LancamentoResponse> criar(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID objetivoId,
            @Valid @RequestBody CriarLancamentoRequest request
    ) {
        ObjetivoLancamentoService.Criacao criacao = lancamentoService.criar(usuarioId, objetivoId, request);
        return ResponseEntity.status(criacao.criado() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(criacao.lancamento());
    }

    @PatchMapping("/{id}")
    public LancamentoResponse corrigir(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID objetivoId,
            @PathVariable UUID id,
            @Valid @RequestBody AtualizarLancamentoRequest request
    ) {
        return lancamentoService.corrigir(usuarioId, objetivoId, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID objetivoId,
            @PathVariable UUID id
    ) {
        lancamentoService.remover(usuarioId, objetivoId, id);
    }
}
