package com.controlerotina.objetivo.dto;

import java.util.List;

import org.jspecify.annotations.Nullable;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Várias metas de uma vez. O tamanho da lista é conferido no service, para responder "Lote inválido". */
public record CriarObjetivosLoteRequest(
        @Nullable
        List<@NotNull @Valid ItemLoteObjetivoRequest> metas
) {
}
