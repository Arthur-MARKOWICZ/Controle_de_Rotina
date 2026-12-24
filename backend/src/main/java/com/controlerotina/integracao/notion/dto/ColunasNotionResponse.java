package com.controlerotina.integracao.notion.dto;

import java.util.List;

/** Colunas utilizáveis de uma base, por uso. */
public record ColunasNotionResponse(ColunaNotion titulo, List<ColunaNotion> prazo, List<ColunaNotion> estimativa,
        List<ColunaNotion> conclusao) {

    public record ColunaNotion(String id, String nome) {
    }
}
