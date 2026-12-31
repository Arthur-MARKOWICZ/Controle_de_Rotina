package com.controlerotina.objetivo.dto;

import java.util.List;

/** Evolução na unidade do alvo; o último acumulado é o avanço. */
public record AlvoEvolucaoResponse(
        int valor,
        String unidade,
        List<PontoAlvoResponse> pontos
) {
}
