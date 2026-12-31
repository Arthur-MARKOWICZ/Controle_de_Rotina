package com.controlerotina.objetivo.dto;

/** Quanto do alvo era esperado até hoje e como o avanço se compara. */
public record RitmoResponse(
        int esperado,
        SituacaoRitmo situacao
) {
}
