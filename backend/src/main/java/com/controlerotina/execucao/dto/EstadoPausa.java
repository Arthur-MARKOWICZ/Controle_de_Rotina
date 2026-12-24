package com.controlerotina.execucao.dto;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

/** Recorte de pausa exposto em {@link ExecucaoResponse}. Acumulado só conta pausas já encerradas. */
public record EstadoPausa(
        boolean pausaAtiva,
        @Nullable Instant pausaIniciadaEm,
        int segundosPausaAcumulados
) {
    public static EstadoPausa nenhuma() {
        return new EstadoPausa(false, null, 0);
    }
}
