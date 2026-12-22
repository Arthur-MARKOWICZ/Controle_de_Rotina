package com.controlerotina.integracao.slack.dto;

import jakarta.validation.constraints.NotBlank;

public record ConfirmarConexaoSlackRequest(@NotBlank String code, @NotBlank String state) {
}
