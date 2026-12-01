package com.controlerotina.integracao.google.client;

import java.time.LocalDate;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

/** Evento do calendário dedicado que o app criou (tem a propriedade privada {@code tarefaId}). */
public record EventoGoogle(UUID tarefaId, @Nullable LocalDate dia, @Nullable String titulo) {
}
