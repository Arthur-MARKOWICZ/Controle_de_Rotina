package com.controlerotina.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record TokenDispositivoRequest(@NotBlank String deviceCode) {
}
