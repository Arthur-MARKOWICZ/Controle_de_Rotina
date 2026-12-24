package com.controlerotina.usuario.dto;

import jakarta.validation.constraints.NotNull;

public record ResumoEmailRequest(
        @NotNull
        Boolean ativo
) {
}
