package com.controlerotina.auth.dto;

import java.time.Instant;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

public record AgenteResponse(UUID id, String rotulo, Instant criadoEm, @Nullable Instant ultimoUsoEm) {
}
