package com.controlerotina.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmarEmailRequest(
        @NotBlank
        @Size(max = 200)
        String token
) {
    public ConfirmarEmailRequest {
        if (token != null) {
            token = token.trim();
        }
    }

    @Override
    public String toString() {
        return "ConfirmarEmailRequest[***]";
    }
}
