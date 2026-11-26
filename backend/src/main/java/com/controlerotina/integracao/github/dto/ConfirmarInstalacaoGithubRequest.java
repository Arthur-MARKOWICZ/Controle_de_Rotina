package com.controlerotina.integracao.github.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Dados que o GitHub devolve no Setup URL e o web repassa para a API. */
public record ConfirmarInstalacaoGithubRequest(
        @NotNull @Positive Long installationId,
        @NotBlank String state
) {
}
