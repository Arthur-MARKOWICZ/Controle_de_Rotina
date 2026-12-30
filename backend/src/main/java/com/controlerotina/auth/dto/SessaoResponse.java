package com.controlerotina.auth.dto;

import java.time.Instant;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

public record SessaoResponse(
        UUID id,
        Instant iniciadaEm,
        @Nullable Instant ultimoUsoEm,
        @Nullable String dispositivo,
        boolean atual
) {
}
