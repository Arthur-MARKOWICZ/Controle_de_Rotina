package com.controlerotina.auth.dto;

import com.controlerotina.usuario.validation.SenhaForte;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RedefinirSenhaRequest(
        @NotBlank
        @Size(max = 200)
        String token,

        @NotBlank
        @SenhaForte
        String novaSenha
) {
    public RedefinirSenhaRequest {
        if (token != null) {
            token = token.trim();
        }
    }

    @Override
    public String toString() {
        return "RedefinirSenhaRequest[***]";
    }
}
