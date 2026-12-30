package com.controlerotina.historico.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.historico.dto.CalibracaoResponse;
import com.controlerotina.historico.dto.HistoricoResumoResponse;
import com.controlerotina.historico.service.HistoricoService;
import com.controlerotina.marco.dto.MarcoResponse;
import com.controlerotina.marco.dto.SemanasCumpridasResponse;
import com.controlerotina.marco.service.MarcoConsultaService;

@RestController
@RequestMapping("/historico")
public class HistoricoController {

    private final HistoricoService historicoService;
    private final MarcoConsultaService marcoConsultaService;

    public HistoricoController(HistoricoService historicoService, MarcoConsultaService marcoConsultaService) {
        this.historicoService = historicoService;
        this.marcoConsultaService = marcoConsultaService;
    }

    @GetMapping("/dia")
    public HistoricoResumoResponse dia(
            @AuthenticationPrincipal UUID usuarioId,
            @RequestParam(required = false) LocalDate data
    ) {
        return historicoService.resumirDia(usuarioId, data);
    }

    @GetMapping("/semana")
    public HistoricoResumoResponse semana(
            @AuthenticationPrincipal UUID usuarioId,
            @RequestParam(required = false) LocalDate semanaInicio
    ) {
        return historicoService.resumirSemana(usuarioId, semanaInicio);
    }

    @GetMapping("/semana/dias")
    public List<HistoricoResumoResponse> semanaPorDia(
            @AuthenticationPrincipal UUID usuarioId,
            @RequestParam LocalDate inicio
    ) {
        return historicoService.semanaPorDia(usuarioId, inicio);
    }

    @GetMapping("/calibracao")
    public CalibracaoResponse calibracao(@AuthenticationPrincipal UUID usuarioId) {
        return historicoService.calibrar(usuarioId);
    }

    @GetMapping("/marcos")
    public List<MarcoResponse> marcos(@AuthenticationPrincipal UUID usuarioId) {
        return marcoConsultaService.listar(usuarioId);
    }

    @GetMapping("/semanas-cumpridas")
    public SemanasCumpridasResponse semanasCumpridas(@AuthenticationPrincipal UUID usuarioId) {
        return marcoConsultaService.consultarSemanas(usuarioId);
    }
}
