package com.controlerotina.auth.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.auth.cookie.RefreshCookieFactory;
import com.controlerotina.auth.dto.AccessTokenResponse;
import com.controlerotina.auth.dto.AgenteResponse;
import com.controlerotina.auth.dto.AutorizacaoDispositivoResponse;
import com.controlerotina.auth.dto.CodigoDispositivoRequest;
import com.controlerotina.auth.dto.CodigoDispositivoResponse;
import com.controlerotina.auth.dto.TokenDispositivoRequest;
import com.controlerotina.auth.service.AuthService;
import com.controlerotina.auth.service.DispositivoService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/auth/dispositivo")
public class DispositivoController {

    private final DispositivoService service;
    private final RefreshCookieFactory refreshCookieFactory;

    public DispositivoController(DispositivoService service, RefreshCookieFactory refreshCookieFactory) {
        this.service = service;
        this.refreshCookieFactory = refreshCookieFactory;
    }

    @PostMapping("/codigo")
    public CodigoDispositivoResponse codigo(@RequestBody(required = false) CodigoDispositivoRequest request) {
        return service.solicitarCodigo(request == null ? null : request.rotulo());
    }

    @PostMapping("/token")
    public ResponseEntity<AccessTokenResponse> token(@Valid @RequestBody TokenDispositivoRequest request) {
        return service.trocar(request.deviceCode())
                .map(this::comCookie)
                .orElseGet(() -> ResponseEntity.accepted().build());
    }

    @GetMapping("/autorizacoes/{userCode}")
    public AutorizacaoDispositivoResponse consultar(@PathVariable String userCode) {
        return service.consultar(userCode);
    }

    @PostMapping("/autorizacoes/{userCode}/aprovar")
    public ResponseEntity<Void> aprovar(@PathVariable String userCode, @AuthenticationPrincipal UUID usuarioId) {
        service.aprovar(userCode, usuarioId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/autorizacoes/{userCode}/negar")
    public ResponseEntity<Void> negar(@PathVariable String userCode, @AuthenticationPrincipal UUID usuarioId) {
        service.negar(userCode, usuarioId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/agentes")
    public List<AgenteResponse> agentes(@AuthenticationPrincipal UUID usuarioId) {
        return service.listarAgentes(usuarioId);
    }

    @DeleteMapping("/agentes/{id}")
    public ResponseEntity<Void> revogar(@PathVariable UUID id, @AuthenticationPrincipal UUID usuarioId) {
        service.revogarAgente(usuarioId, id);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<AccessTokenResponse> comCookie(AuthService.SessaoTokens sessao) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookieFactory.criar(sessao.refreshToken(), sessao.lembrar()).toString())
                .body(sessao.access());
    }
}
