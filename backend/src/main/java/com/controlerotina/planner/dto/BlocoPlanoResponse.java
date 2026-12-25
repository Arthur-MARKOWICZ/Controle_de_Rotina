package com.controlerotina.planner.dto;

import org.jspecify.annotations.Nullable;

import java.time.LocalTime;
import java.util.UUID;

import com.controlerotina.habito.entity.Habito;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.motor.MotivoBloco;
import com.controlerotina.tarefa.entity.Tarefa;
import com.fasterxml.jackson.annotation.JsonFormat;

public record BlocoPlanoResponse(
        UUID id,
        int duracaoMinutos,
        int ordem,
        OrigemBloco origem,
        @Nullable UUID tarefaId,
        @Nullable UUID habitoId,
        @Nullable TarefaResumoResponse tarefa,
        @Nullable HabitoResumoResponse habito,
        @Nullable @JsonFormat(pattern = "HH:mm") LocalTime horaInicio,
        boolean foraDaJanela,
        boolean podeDividir,
        @Nullable MotivoBloco motivo
) {
    public static BlocoPlanoResponse from(BlocoPlano bloco, Tarefa tarefa) {
        return from(bloco, tarefa, null, false);
    }

    public static BlocoPlanoResponse from(
            BlocoPlano bloco, Tarefa tarefa, String projetoNome, boolean podeDividir) {
        return new BlocoPlanoResponse(
                bloco.getId(),
                bloco.getDuracaoMinutos(),
                bloco.getOrdem(),
                OrigemBloco.TAREFA,
                bloco.getTarefaId(),
                null,
                TarefaResumoResponse.from(tarefa, projetoNome),
                null,
                bloco.getHoraInicio(),
                bloco.isForaJanela(),
                podeDividir,
                bloco.getMotivo()
        );
    }

    public static BlocoPlanoResponse fromHabito(BlocoPlano bloco, Habito habito) {
        return new BlocoPlanoResponse(
                bloco.getId(),
                bloco.getDuracaoMinutos(),
                bloco.getOrdem(),
                OrigemBloco.HABITO,
                null,
                bloco.getHabitoId(),
                null,
                HabitoResumoResponse.from(habito),
                bloco.getHoraInicio(),
                bloco.isForaJanela(),
                false,
                bloco.getMotivo()
        );
    }
}
