package com.controlerotina.tarefa.dto;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PreviaExclusaoLoteRequest(
        @Nullable @Size(max = 500) List<@NotNull UUID> ids,
        @Nullable @Valid TarefaLoteFiltroRequest filtro
) {
}
