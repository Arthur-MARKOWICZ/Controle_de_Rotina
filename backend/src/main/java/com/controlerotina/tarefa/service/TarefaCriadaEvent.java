package com.controlerotina.tarefa.service;

import java.util.UUID;

/** Publicado por {@code TarefaService.criar} (todas as entradas); ouvido só depois do commit. */
public record TarefaCriadaEvent(UUID usuarioId, UUID tarefaId) {
}
