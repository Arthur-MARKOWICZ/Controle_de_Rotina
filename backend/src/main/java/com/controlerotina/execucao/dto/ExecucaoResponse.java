package com.controlerotina.execucao.dto;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.xp.dto.XpConclusaoResponse;

public record ExecucaoResponse(
        @Nullable UUID id,
        @Nullable UUID blocoPlanoId,
        StatusExecucao status,
        @Nullable Instant iniciadoEm,
        @Nullable Instant concluidoEm,
        @Nullable Instant abortadoEm,
        @Nullable XpConclusaoResponse xp,
        boolean pausaAtiva,
        @Nullable Instant pausaIniciadaEm,
        int segundosPausaAcumulados
) {
    public static ExecucaoResponse from(Execucao execucao) {
        return from(execucao, null, EstadoPausa.nenhuma());
    }

    public static ExecucaoResponse from(Execucao execucao, XpConclusaoResponse xp) {
        return from(execucao, xp, EstadoPausa.nenhuma());
    }

    public static ExecucaoResponse from(Execucao execucao, EstadoPausa pausa) {
        return from(execucao, null, pausa);
    }

    public static ExecucaoResponse from(Execucao execucao, XpConclusaoResponse xp, EstadoPausa pausa) {
        EstadoPausa estado = pausa == null ? EstadoPausa.nenhuma() : pausa;
        return new ExecucaoResponse(
                execucao.getId(),
                execucao.getBlocoPlanoId(),
                execucao.getStatus(),
                execucao.getIniciadoEm(),
                execucao.getConcluidoEm(),
                execucao.getAbortadoEm(),
                xp,
                estado.pausaAtiva(),
                estado.pausaIniciadaEm(),
                estado.segundosPausaAcumulados()
        );
    }

    public static ExecucaoResponse efetiva(Execucao execucao) {
        return efetiva(execucao, EstadoPausa.nenhuma());
    }

    public static ExecucaoResponse efetiva(Execucao execucao, EstadoPausa pausa) {
        if (execucao == null) {
            return new ExecucaoResponse(
                    null,
                    null,
                    StatusExecucao.NAO_INICIADO,
                    null,
                    null,
                    null,
                    null,
                    false,
                    null,
                    0
            );
        }
        return from(execucao, pausa);
    }
}
