package com.controlerotina.integracao.google.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Janela diária em horário de Brasília, {@code HH:mm}. */
public record JanelaOcupacaoRequest(
        @NotNull @Pattern(regexp = JanelaOcupacaoRequest.HORA) String inicio,
        @NotNull @Pattern(regexp = JanelaOcupacaoRequest.HORA) String fim
) {
    static final String HORA = "([01]\\d|2[0-3]):[0-5]\\d";
}
