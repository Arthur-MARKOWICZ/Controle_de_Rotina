package com.controlerotina.tarefa.dto;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

public record TarefaLoteItemResponse(
        UUID id,
        @Nullable String titulo
) {
}
