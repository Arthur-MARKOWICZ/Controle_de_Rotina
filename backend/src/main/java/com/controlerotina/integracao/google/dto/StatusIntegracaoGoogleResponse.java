package com.controlerotina.integracao.google.dto;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.controlerotina.integracao.google.entity.GoogleCalendarConexao;
import com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle;

/** Status da conexão com o Google Calendar. Nunca expõe token, {@code calendarId} nem e-mail da conta. */
public record StatusIntegracaoGoogleResponse(
        boolean disponivel,
        boolean conectado,
        @Nullable SituacaoConexaoGoogle situacao,
        @Nullable Instant conectadoEm,
        boolean permissaoAgenda,
        @Nullable JanelaOcupacaoResponse janelaOcupacao
) {

    public static StatusIntegracaoGoogleResponse de(boolean disponivel, @Nullable GoogleCalendarConexao conexao) {
        if (conexao == null) {
            return new StatusIntegracaoGoogleResponse(disponivel, false, null, null, false, null);
        }
        return new StatusIntegracaoGoogleResponse(disponivel, true, conexao.getSituacao(), conexao.getCreatedAt(),
                conexao.isPermissaoAgenda(), JanelaOcupacaoResponse.de(conexao));
    }
}
