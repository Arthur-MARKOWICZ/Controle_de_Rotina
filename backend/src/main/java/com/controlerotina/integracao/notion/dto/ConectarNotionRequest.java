package com.controlerotina.integracao.notion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConectarNotionRequest(@NotBlank @Size(max = 500) String token) {

    @Override
    public String toString() {
        return "ConectarNotionRequest[token=***]";
    }
}
