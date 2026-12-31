package com.controlerotina.objetivo.dto;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Minutos concluídos acumulados por dia, na mesma base do progresso.
 * {@code alvo} é a mesma evolução na unidade do alvo, nulo sem alvo.
 * {@code antesDoHistorico} reúne o que não tem data (tarefas finalizadas antes do registro de finalização).
 */
public record ObjetivoEvolucaoResponse(
        int antesDoHistorico,
        List<PontoEvolucaoResponse> pontos,
        @Nullable AlvoEvolucaoResponse alvo
) {
}
