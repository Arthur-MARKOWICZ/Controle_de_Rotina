package com.controlerotina.calendario.dto;

import org.jspecify.annotations.Nullable;

import java.time.LocalTime;
import java.util.UUID;

import com.controlerotina.calendario.CalendarioAgregador;
import com.controlerotina.tarefa.entity.Prioridade;
import com.fasterxml.jackson.annotation.JsonFormat;

public record CalendarioBlocoResponse(
        UUID id,
        @Nullable UUID tarefaId,
        @Nullable UUID habitoId,
        String titulo,
        int duracaoMinutos,
        int ordem,
        @Nullable Prioridade prioridade,
        @Nullable @JsonFormat(pattern = "HH:mm") LocalTime horaInicio,
        boolean foraDaJanela
) {
    public static CalendarioBlocoResponse from(CalendarioAgregador.BlocoInput bloco) {
        return new CalendarioBlocoResponse(
                bloco.id(),
                bloco.tarefaId(),
                bloco.habitoId(),
                bloco.titulo(),
                bloco.duracaoMinutos(),
                bloco.ordem(),
                bloco.prioridade(),
                bloco.horaInicio(),
                bloco.foraDaJanela()
        );
    }
}
