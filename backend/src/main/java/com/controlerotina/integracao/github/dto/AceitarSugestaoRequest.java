package com.controlerotina.integracao.github.dto;

import org.jspecify.annotations.Nullable;

import com.controlerotina.tarefa.entity.Prioridade;

import jakarta.validation.constraints.Min;

public record AceitarSugestaoRequest(
        @Nullable @Min(1) Integer duracaoMinutos,
        @Nullable Prioridade prioridade
) {
}
