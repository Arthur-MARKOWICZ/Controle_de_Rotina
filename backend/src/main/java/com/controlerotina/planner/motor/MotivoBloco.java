package com.controlerotina.planner.motor;

import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

import com.controlerotina.tarefa.entity.Prioridade;

/** Retrato da decisão que pôs o bloco no plano; os dados só existem nas origens do motor para tarefas. */
public record MotivoBloco(
        Origem origem,
        @Nullable Prioridade prioridade,
        @Nullable LocalDate prazo,
        @Nullable Boolean atrasada,
        @Nullable Integer saldoMinutos
) {
    public enum Origem {
        RESERVA_PROJETO, PRIORIDADE, HABITO, MANUAL, AVULSO
    }

    public static MotivoBloco de(Origem origem) {
        return new MotivoBloco(origem, null, null, null, null);
    }
}
