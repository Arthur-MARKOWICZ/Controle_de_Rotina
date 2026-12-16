package com.controlerotina.auth.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.controlerotina.auth.dto.EsqueciSenhaRequest;
import com.controlerotina.auth.dto.RedefinirSenhaRequest;
import com.controlerotina.auth.service.SenhaRedefinicaoService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/auth/senha")
public class SenhaRedefinicaoController {

    private final SenhaRedefinicaoService service;

    public SenhaRedefinicaoController(SenhaRedefinicaoService service) {
        this.service = service;
    }

    /** Sempre 202, exista a conta ou não. */
    @PostMapping("/esqueci")
    public ResponseEntity<Void> esqueci(@Valid @RequestBody EsqueciSenhaRequest request) {
        service.solicitar(request.email());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/redefinir")
    public ResponseEntity<Void> redefinir(@Valid @RequestBody RedefinirSenhaRequest request) {
        service.redefinir(request.token(), request.novaSenha());
        return ResponseEntity.noContent().build();
    }
}
