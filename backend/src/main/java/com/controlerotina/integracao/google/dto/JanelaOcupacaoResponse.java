package com.controlerotina.integracao.google.dto;

import org.jspecify.annotations.Nullable;

import com.controlerotina.integracao.google.entity.GoogleCalendarConexao;

public record JanelaOcupacaoResponse(String inicio, String fim) {

    /** {@code null} quando o desconto está desativado. */
    public static @Nullable JanelaOcupacaoResponse de(GoogleCalendarConexao conexao) {
        if (conexao.getOcupacaoInicio() == null || conexao.getOcupacaoFim() == null) {
            return null;
        }
        return new JanelaOcupacaoResponse(conexao.getOcupacaoInicio().toString(), conexao.getOcupacaoFim().toString());
    }
}
