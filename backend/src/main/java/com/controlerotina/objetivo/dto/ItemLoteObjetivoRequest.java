package com.controlerotina.objetivo.dto;

import java.time.LocalDate;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.controlerotina.habito.dto.CriarHabitoRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Uma meta do lote. O {@code id} é gerado pelo cliente, o que torna a repetição do envio inofensiva. */
public record ItemLoteObjetivoRequest(
        @NotNull
        UUID id,

        @NotBlank
        @Size(max = 80)
        String titulo,

        @Nullable
        LocalDate inicio,

        @Nullable
        LocalDate prazo,

        @Nullable
        AlvoLoteRequest alvo,

        @Nullable
        UUID habitoId,

        @Valid
        @Nullable
        CriarHabitoRequest habitoNovo
) {
    public ItemLoteObjetivoRequest {
        if (titulo != null) {
            titulo = titulo.trim();
        }
    }
}
