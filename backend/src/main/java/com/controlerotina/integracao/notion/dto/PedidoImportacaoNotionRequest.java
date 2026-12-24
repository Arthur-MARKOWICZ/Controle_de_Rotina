package com.controlerotina.integracao.notion.dto;

import org.jspecify.annotations.Nullable;

import com.controlerotina.integracao.notion.service.NotionPlanejamento.Unidade;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Base e ids das colunas escolhidas; coluna nula = não importar aquele campo. */
public record PedidoImportacaoNotionRequest(
        @NotBlank @Size(max = 36) String baseId,
        @Nullable @Size(max = 100) String prazo,
        @Nullable @Size(max = 100) String estimativa,
        @NotNull Unidade unidade,
        @Nullable @Size(max = 100) String conclusao
) {
}
