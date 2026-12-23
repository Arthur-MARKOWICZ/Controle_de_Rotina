package com.controlerotina.calendario.dto;

import org.jspecify.annotations.Nullable;

import jakarta.validation.constraints.Pattern;

/** {@code inicioDia} nulo = blocos como evento de dia inteiro. */
public record ConfigurarIcalFeedRequest(
        @Nullable @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "use o formato HH:mm") String inicioDia
) {
}
