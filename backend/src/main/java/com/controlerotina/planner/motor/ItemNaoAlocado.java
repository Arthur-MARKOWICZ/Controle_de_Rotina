package com.controlerotina.planner.motor;

import java.time.LocalDate;
import java.util.UUID;

public record ItemNaoAlocado(
        TipoOrigemAlocacao tipo,
        UUID id,
        String titulo,
        int duracaoMinutos,
        MotivoNaoAlocado motivo,
        Integer minutosFora,
        LocalDate prazo
) {
    /** Sem saldo nem prazo: hábitos e omitidos por ajuste manual. */
    public ItemNaoAlocado(
            TipoOrigemAlocacao tipo, UUID id, String titulo, int duracaoMinutos, MotivoNaoAlocado motivo) {
        this(tipo, id, titulo, duracaoMinutos, motivo, null, null);
    }
}
