package com.controlerotina.marco.dto;

import java.time.LocalDate;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.controlerotina.marco.entity.TipoMarco;

/** {@code limite} em semanas ou horas, conforme o tipo; objetivo só nos marcos de horas. */
public record MarcoResponse(
        TipoMarco tipo,
        int limite,
        LocalDate alcancadoEm,
        @Nullable UUID objetivoId,
        @Nullable String objetivoTitulo
) {
}
