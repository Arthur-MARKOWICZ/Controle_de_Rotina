package com.controlerotina.integracao.notion.dto;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.controlerotina.integracao.notion.service.NotionPlanejamento.AvisoNotion;
import com.controlerotina.integracao.notion.service.NotionPlanejamento.LinhaIgnorada;

public record PreviaNotionResponse(List<LinhaNova> novas, List<LinhaIgnorada> ignoradas, int restantes,
        boolean leituraParcial) {

    public record LinhaNova(String titulo, @Nullable Instant prazo, int duracaoMinutos, List<AvisoNotion> avisos) {
    }
}
