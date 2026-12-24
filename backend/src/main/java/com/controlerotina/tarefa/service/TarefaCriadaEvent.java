package com.controlerotina.tarefa.service;

import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import com.controlerotina.auth.jwt.JwtAuthenticationFilter;

/** Publicado para tarefa nova (criação e recorrência); ouvido só depois do commit. */
public record TarefaCriadaEvent(UUID usuarioId, UUID tarefaId) {

    /** Agente MCP não usa o GitHub do usuário: tarefa criada por ele não vira issue automática. */
    static void publicar(ApplicationEventPublisher eventos, UUID usuarioId, UUID tarefaId) {
        RequestAttributes requisicao = RequestContextHolder.getRequestAttributes();
        if (requisicao == null || requisicao.getAttribute(
                JwtAuthenticationFilter.ATRIBUTO_AGENTE, RequestAttributes.SCOPE_REQUEST) == null) {
            eventos.publishEvent(new TarefaCriadaEvent(usuarioId, tarefaId));
        }
    }
}
