package com.controlerotina.tarefa.dto;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

public record AcoesTarefasLoteResponse(
        List<TarefaLoteItemResponse> aplicadas,
        List<TarefaLoteFalhaResponse> falhas,
        List<UUID> idsExcluidos,
        @Nullable Integer xpTotal
) {
}
