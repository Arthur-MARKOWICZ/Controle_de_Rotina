package com.controlerotina.integracao.slack.dto;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.controlerotina.integracao.slack.entity.SituacaoConexaoSlack;
import com.controlerotina.integracao.slack.entity.SlackConexao;

/** Status da conexão com o Slack. Nunca expõe token nem IDs do Slack. */
public record StatusIntegracaoSlackResponse(
        boolean disponivel,
        boolean conectado,
        @Nullable SituacaoConexaoSlack situacao,
        @Nullable String canal,
        @Nullable String erroEnvio,
        @Nullable Instant conectadoEm
) {

    public static StatusIntegracaoSlackResponse de(boolean disponivel, @Nullable SlackConexao c) {
        if (c == null) {
            return new StatusIntegracaoSlackResponse(disponivel, false, null, null, null, null);
        }
        return new StatusIntegracaoSlackResponse(disponivel, true, c.getSituacao(), c.getCanal(), c.getErroEnvio(),
                c.getCreatedAt());
    }
}
