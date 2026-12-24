package com.controlerotina.calendario.dto;

import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;

import com.controlerotina.calendario.CalendarioAgregador;
import com.controlerotina.capacidade.entity.OrigemCapacidade;
import com.controlerotina.habito.dto.HabitoDoDiaResponse;
import com.controlerotina.planner.entity.StatusPlano;

public record CalendarioDiaResponse(
        LocalDate data,
        int capacidadeMinutos,
        int minutosOcupados,
        int minutosForaDasJanelas,
        OrigemCapacidade origemCapacidade,
        int minutosAlocados,
        boolean sobrecarga,
        @Nullable StatusPlano statusPlano,
        @Nullable CalendarioPlanoResponse plano,
        List<CalendarioTarefaPrazoResponse> tarefasComPrazo,
        List<HabitoDoDiaResponse> habitosDoDia
) {
    public static CalendarioDiaResponse from(
            CalendarioAgregador.DiaMontado dia,
            int minutosOcupados,
            int minutosForaDasJanelas,
            List<HabitoDoDiaResponse> habitosDoDia
    ) {
        return new CalendarioDiaResponse(
                dia.data(),
                dia.capacidadeMinutos(),
                minutosOcupados,
                minutosForaDasJanelas,
                dia.origemCapacidade(),
                dia.minutosAlocados(),
                dia.sobrecarga(),
                dia.statusPlano(),
                dia.plano() == null ? null : CalendarioPlanoResponse.from(dia.plano()),
                dia.tarefasComPrazo().stream().map(CalendarioTarefaPrazoResponse::from).toList(),
                habitosDoDia == null ? List.of() : habitosDoDia
        );
    }
}
