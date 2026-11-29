package com.controlerotina.tarefa.dto;

/**
 * Prévia da issue que seria criada: repo de destino, visibilidade atual no GitHub e o texto padrão
 * (título e descrição da tarefa; {@code corpo} vazio quando não há descrição).
 */
public record PreviaIssueGithubResponse(String repo, boolean privado, String titulo, String corpo) {
}
