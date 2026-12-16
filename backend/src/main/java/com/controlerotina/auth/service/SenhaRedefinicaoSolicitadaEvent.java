package com.controlerotina.auth.service;

/** Publicado dentro da transação do pedido; o e-mail sai depois do commit, fora da request. */
public record SenhaRedefinicaoSolicitadaEvent(String email, String nome, String token) {

    @Override
    public String toString() {
        return "SenhaRedefinicaoSolicitadaEvent[email=" + email + "]";
    }
}
