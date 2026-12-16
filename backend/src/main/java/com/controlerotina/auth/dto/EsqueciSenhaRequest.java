package com.controlerotina.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EsqueciSenhaRequest(
        @NotBlank
        @Email
        @Size(max = 255)
        String email
) {
    public EsqueciSenhaRequest {
        if (email != null) {
            email = email.trim();
        }
    }
}
