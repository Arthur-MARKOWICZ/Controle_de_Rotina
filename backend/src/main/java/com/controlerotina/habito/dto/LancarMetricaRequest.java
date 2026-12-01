package com.controlerotina.habito.dto;

import jakarta.validation.constraints.NotNull;

public record LancarMetricaRequest(
        @NotNull
        Integer delta
) {
}
