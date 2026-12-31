package com.controlerotina.auth.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.auth.dto.SessaoResponse;
import com.controlerotina.auth.jwt.JwtAuthenticationFilter;
import com.controlerotina.auth.service.SessaoService;
import com.controlerotina.shared.exception.AgenteSemPermissaoException;

@RestController
@RequestMapping("/auth/sessoes")
public class SessaoController {

    private final SessaoService sessaoService;

    public SessaoController(SessaoService sessaoService) {
        this.sessaoService = sessaoService;
    }

    @GetMapping
    public List<SessaoResponse> listar(
            @AuthenticationPrincipal UUID usuarioId,
            @CookieValue(value = "refresh_token", required = false) String refreshToken,
            @RequestAttribute(name = JwtAuthenticationFilter.ATRIBUTO_AGENTE, required = false) Boolean agente
    ) {
        recusarAgente(agente);
        return sessaoService.listar(usuarioId, refreshToken);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> revogar(
            @PathVariable UUID id,
            @AuthenticationPrincipal UUID usuarioId,
            @RequestAttribute(name = JwtAuthenticationFilter.ATRIBUTO_AGENTE, required = false) Boolean agente
    ) {
        recusarAgente(agente);
        sessaoService.revogar(usuarioId, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/revogar-outras")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> revogarOutras(
            @AuthenticationPrincipal UUID usuarioId,
            @CookieValue(value = "refresh_token", required = false) String refreshToken,
            @RequestAttribute(name = JwtAuthenticationFilter.ATRIBUTO_AGENTE, required = false) Boolean agente
    ) {
        recusarAgente(agente);
        sessaoService.revogarOutras(usuarioId, refreshToken);
        return ResponseEntity.noContent().build();
    }

    private static void recusarAgente(Boolean agente) {
        if (Boolean.TRUE.equals(agente)) {
            throw new AgenteSemPermissaoException();
        }
    }
}
