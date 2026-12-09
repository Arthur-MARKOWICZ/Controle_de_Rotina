package com.controlerotina.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank
        @Email
        @Size(max = 255)
        String email,

        @NotBlank
        String senha,

        Boolean lembrar
) {
    public LoginRequest {
        if (email != null) {
            email = email.trim();
        }
    }
}
