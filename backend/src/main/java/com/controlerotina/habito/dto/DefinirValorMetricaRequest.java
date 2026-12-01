package com.controlerotina.habito.dto;

import jakarta.validation.constraints.NotNull;

public record DefinirValorMetricaRequest(
        @NotNull
        Integer valor
) {
}
