package com.controlerotina.integracao.google.dto;

import jakarta.validation.constraints.NotBlank;

public record ConfirmarConexaoGoogleRequest(@NotBlank String code, @NotBlank String state) {
}
