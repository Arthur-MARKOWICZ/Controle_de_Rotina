package com.controlerotina.execucao.dto;

import java.time.LocalTime;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.controlerotina.planner.entity.BlocoPlano;
import com.fasterxml.jackson.annotation.JsonFormat;

public record BlocoExecucaoResponse(
        UUID id,
        int duracaoMinutos,
        int ordem,
        @Nullable @JsonFormat(pattern = "HH:mm") LocalTime horaInicio,
        boolean foraDaJanela
) {
    public static BlocoExecucaoResponse from(BlocoPlano bloco) {
        return new BlocoExecucaoResponse(
                bloco.getId(),
                bloco.getDuracaoMinutos(),
                bloco.getOrdem(),
                bloco.getHoraInicio(),
                bloco.isForaJanela()
        );
    }
}
