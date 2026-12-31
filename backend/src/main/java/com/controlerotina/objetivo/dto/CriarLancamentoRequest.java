package com.controlerotina.objetivo.dto;

import java.time.LocalDate;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

/** {@code id} é gerado pelo cliente. Data e valor são validados no service. */
public record CriarLancamentoRequest(
        @NotNull
        UUID id,

        @Nullable
        LocalDate data,

        @JsonDeserialize(using = InteiroEstrito.class)
        @Nullable
        Integer valor
) {
}
