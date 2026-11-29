package com.controlerotina.tarefa.dto;

import org.jspecify.annotations.Nullable;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Texto da issue a criar a partir da tarefa. Campo omitido (ou {@code null}) usa o da tarefa; {@code corpo}
 * vazio cria a issue sem corpo. Nada é aparado nem truncado: o usuário vê o que vai ao GitHub.
 */
public record CriarIssueGithubRequest(
        @Nullable
        @Size(max = 256)
        @Pattern(regexp = "(?s).*\\S.*", message = "não pode ficar em branco")
        String titulo,

        @Nullable
        @Size(max = 65536)
        String corpo
) {
    public static final CriarIssueGithubRequest VAZIO = new CriarIssueGithubRequest(null, null);
}
