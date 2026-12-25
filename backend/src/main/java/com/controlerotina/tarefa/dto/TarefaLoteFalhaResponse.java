package com.controlerotina.tarefa.dto;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

public record TarefaLoteFalhaResponse(
        UUID id,
        @Nullable String titulo,
        String motivo
) {
}
