package com.controlerotina.projeto.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.auth.jwt.JwtAuthenticationFilter;
import com.controlerotina.shared.exception.AgenteSemPermissaoException;
import com.controlerotina.pendencia.dto.CriarEsperaRequest;
import com.controlerotina.pendencia.dto.EsperaResumo;
import com.controlerotina.pendencia.entity.TipoRecursoEspera;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.shared.dto.ReordenarRequest;
import com.controlerotina.projeto.dto.AtualizarProjetoRequest;
import com.controlerotina.projeto.dto.CriarProjetoRequest;
import com.controlerotina.projeto.dto.ProjetoResponse;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.service.ProjetoService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/projetos")
public class ProjetoController {

    private static final int SIZE_MAX = 100;
    private static final int SIZE_DEFAULT = 20;

    private final ProjetoService projetoService;
    private final EsperaService esperaService;

    public ProjetoController(ProjetoService projetoService, EsperaService esperaService) {
        this.projetoService = projetoService;
        this.esperaService = esperaService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjetoResponse criar(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody CriarProjetoRequest request
    ) {
        return projetoService.criar(usuarioId, request);
    }

    @GetMapping
    public PagedModel<ProjetoResponse> listar(
            @AuthenticationPrincipal UUID usuarioId,
            @RequestParam(required = false) StatusProjeto status,
            @RequestParam(required = false) List<UUID> tagId,
            Pageable pageable
    ) {
        return new PagedModel<>(projetoService.listar(usuarioId, status, tagId, normalizarPageable(pageable)));
    }

    @PostMapping("/{id}/esperas")
    @ResponseStatus(HttpStatus.CREATED)
    public EsperaResumo criarEspera(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID id,
            @Valid @RequestBody CriarEsperaRequest request
    ) {
        return esperaService.criar(usuarioId, TipoRecursoEspera.PROJETO, id, request);
    }

    @GetMapping("/{id}/esperas")
    public List<EsperaResumo> listarEsperas(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID id
    ) {
        return esperaService.listar(usuarioId, TipoRecursoEspera.PROJETO, id);
    }

    @DeleteMapping("/{id}/esperas/{esperaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirEspera(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID id,
            @PathVariable UUID esperaId
    ) {
        esperaService.excluir(usuarioId, TipoRecursoEspera.PROJETO, id, esperaId);
    }

    @GetMapping("/{id}")
    public ProjetoResponse buscar(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID id
    ) {
        return projetoService.buscarPorId(usuarioId, id);
    }

    @PatchMapping("/{id}")
    public ProjetoResponse atualizar(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID id,
            @Valid @RequestBody AtualizarProjetoRequest request,
            @RequestAttribute(name = JwtAuthenticationFilter.ATRIBUTO_AGENTE, required = false) Boolean agente
    ) {
        if (Boolean.TRUE.equals(agente) && request.githubPresente()) {
            throw new AgenteSemPermissaoException();
        }
        return projetoService.atualizar(usuarioId, id, request);
    }

    @PostMapping("/{id}/arquivar")
    public ProjetoResponse arquivar(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID id
    ) {
        return projetoService.arquivar(usuarioId, id);
    }

    @PostMapping("/{id}/reativar")
    public ProjetoResponse reativar(
            @AuthenticationPrincipal UUID usuarioId,
            @PathVariable UUID id
    ) {
        return projetoService.reativar(usuarioId, id);
    }

    @PutMapping("/ordem")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reordenar(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody ReordenarRequest request
    ) {
        projetoService.reordenar(usuarioId, request.ids());
    }

    private static Pageable normalizarPageable(Pageable pageable) {
        int size = pageable.getPageSize() <= 0 ? SIZE_DEFAULT : Math.min(pageable.getPageSize(), SIZE_MAX);
        int page = Math.max(pageable.getPageNumber(), 0);
        Sort sort = pageable.getSort().isSorted()
                ? pageable.getSort()
                : Sort.by(Sort.Order.asc("ordem"), Sort.Order.asc("createdAt"));
        return PageRequest.of(page, size, sort);
    }
}
