package com.controlerotina.integracao.notion.dto;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

public record StatusIntegracaoNotionResponse(boolean disponivel, boolean conectado, @Nullable Instant conectadoEm) {
}
