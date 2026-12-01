package com.controlerotina.tarefa.service;

import java.util.UUID;

/**
 * Publicado dentro da transação que cria, atualiza, exclui ou restaura uma tarefa. Quem reage (ex.:
 * sincronização com o Google Calendar) deve esperar o commit e nunca falhar a operação de origem.
 */
public record TarefaAlteradaEvent(UUID usuarioId) {
}
