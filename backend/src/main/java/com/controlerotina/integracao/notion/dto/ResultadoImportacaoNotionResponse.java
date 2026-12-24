package com.controlerotina.integracao.notion.dto;

public record ResultadoImportacaoNotionResponse(int criadas, int ignoradas, int restantes, boolean leituraParcial) {
}
