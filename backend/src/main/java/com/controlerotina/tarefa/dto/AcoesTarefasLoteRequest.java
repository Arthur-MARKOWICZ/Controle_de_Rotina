package com.controlerotina.tarefa.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AcoesTarefasLoteRequest(
        @NotNull AcaoTarefaLote acao,
        @Nullable @Size(max = 500) List<@NotNull UUID> ids,
        @Nullable @Valid TarefaLoteFiltroRequest filtro,
        @Nullable Instant prazo,
        @Nullable Boolean semPrazo,
        @Nullable UUID projetoId,
        @Nullable Boolean semProjeto,
        @Nullable @Size(max = 100) List<@NotNull UUID> tagIds
) {
}
