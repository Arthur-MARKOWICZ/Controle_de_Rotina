package com.controlerotina.calendario.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

import com.controlerotina.calendario.dto.ConfigurarIcalFeedRequest;
import com.controlerotina.calendario.dto.IcalFeedResponse;
import com.controlerotina.calendario.dto.IcalFeedTokenResponse;
import com.controlerotina.calendario.service.IcalFeedService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/calendario")
public class IcalFeedController {

    private static final MediaType TEXT_CALENDAR = new MediaType("text", "calendar", StandardCharsets.UTF_8);

    private final IcalFeedService icalFeedService;

    public IcalFeedController(IcalFeedService icalFeedService) {
        this.icalFeedService = icalFeedService;
    }

    @GetMapping("/feed")
    public IcalFeedResponse consultarFeed(@AuthenticationPrincipal UUID usuarioId) {
        return icalFeedService.consultar(usuarioId);
    }

    @PostMapping("/feed")
    @ResponseStatus(HttpStatus.CREATED)
    public IcalFeedTokenResponse gerarFeed(@AuthenticationPrincipal UUID usuarioId) {
        return new IcalFeedTokenResponse(icalFeedService.gerar(usuarioId));
    }

    @PutMapping("/feed")
    public IcalFeedResponse configurarFeed(
            @AuthenticationPrincipal UUID usuarioId,
            @Valid @RequestBody ConfigurarIcalFeedRequest request
    ) {
        LocalTime inicioDia = request.inicioDia() == null ? null : LocalTime.parse(request.inicioDia());
        return icalFeedService.configurar(usuarioId, inicioDia);
    }

    @DeleteMapping("/feed")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desativarFeed(@AuthenticationPrincipal UUID usuarioId) {
        icalFeedService.desativar(usuarioId);
    }

    /** Sem sessão: o token na URL é a credencial (ver SecurityConfig). */
    @GetMapping("/feed.ics")
    public ResponseEntity<String> baixarFeed(@RequestParam(defaultValue = "") String token) {
        return ResponseEntity.ok()
                .contentType(TEXT_CALENDAR)
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(icalFeedService.montar(token));
    }
}
