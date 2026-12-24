package com.controlerotina.capacidade.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.capacidade.dto.JanelaHorarioItem;
import com.controlerotina.capacidade.service.JanelaHorarioService;

@RestController
@RequestMapping("/capacidades/janelas")
public class JanelaHorarioController {

    private final JanelaHorarioService janelaHorarioService;

    public JanelaHorarioController(JanelaHorarioService janelaHorarioService) {
        this.janelaHorarioService = janelaHorarioService;
    }

    @GetMapping
    public List<JanelaHorarioItem> listar(@AuthenticationPrincipal UUID usuarioId) {
        return janelaHorarioService.listar(usuarioId);
    }

    @PutMapping
    public List<JanelaHorarioItem> substituir(
            @AuthenticationPrincipal UUID usuarioId,
            @RequestBody List<JanelaHorarioItem> janelas
    ) {
        return janelaHorarioService.substituir(usuarioId, janelas);
    }
}
