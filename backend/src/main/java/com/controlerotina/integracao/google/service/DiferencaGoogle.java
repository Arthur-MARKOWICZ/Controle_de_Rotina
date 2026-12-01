package com.controlerotina.integracao.google.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.integracao.google.entity.GoogleCalendarEvento;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;

/** Função pura da reconciliação (design D6): desejado x existente, sem banco nem Google. */
public final class DiferencaGoogle {

    /** Status que merecem evento. */
    public static final Set<StatusTarefa> STATUS_ELEGIVEIS =
            EnumSet.of(StatusTarefa.PENDENTE, StatusTarefa.EM_PROGRESSO, StatusTarefa.ATRASADA);

    private DiferencaGoogle() {
    }

    /** O evento que a tarefa deve ter: dia civil do prazo em BRT e título. */
    public record Desejado(UUID tarefaId, LocalDate dia, String titulo) {
    }

    /** O que existe hoje para a tarefa; {@code dia}/{@code titulo} nulos = o evento não está no Google. */
    public record Existente(UUID tarefaId, @Nullable LocalDate dia, @Nullable String titulo) {
        public static Existente de(GoogleCalendarEvento vinculo) {
            return new Existente(vinculo.getTarefaId(), vinculo.getDataDia(), vinculo.getTitulo());
        }
    }

    public record Resultado(List<Desejado> criar, List<Desejado> atualizar, List<UUID> apagar) {
        public boolean vazio() {
            return criar.isEmpty() && atualizar.isEmpty() && apagar.isEmpty();
        }
    }

    /** Filtra as tarefas elegíveis do usuário (defesa em profundidade além da consulta) em ordem estável. */
    public static List<Desejado> desejados(UUID usuarioId, Collection<Tarefa> tarefas) {
        return tarefas.stream()
                .filter(t -> usuarioId.equals(t.getUsuarioId()) && t.getDeletedAt() == null
                        && t.getPrazo() != null && STATUS_ELEGIVEIS.contains(t.getStatus()))
                .sorted(Comparator.comparing((Tarefa t) -> t.getPrazo()).thenComparing(Tarefa::getId))
                .map(t -> new Desejado(t.getId(), diaBrt(t.getPrazo()), t.getTitulo()))
                .toList();
    }

    public static LocalDate diaBrt(Instant prazo) {
        return prazo.atZone(PeriodoBRT.ZONE).toLocalDate();
    }

    public static Resultado calcular(Collection<Desejado> desejados, Collection<Existente> existentes) {
        Map<UUID, Existente> porTarefa = new HashMap<>();
        existentes.forEach(e -> porTarefa.put(e.tarefaId(), e));
        List<Desejado> criar = new ArrayList<>();
        List<Desejado> atualizar = new ArrayList<>();
        Set<UUID> querem = new java.util.HashSet<>();
        for (Desejado d : desejados) {
            querem.add(d.tarefaId());
            Existente e = porTarefa.get(d.tarefaId());
            if (e == null) {
                criar.add(d);
            } else if (!d.dia().equals(e.dia()) || !d.titulo().equals(e.titulo())) {
                atualizar.add(d);
            }
        }
        List<UUID> apagar = existentes.stream().map(Existente::tarefaId).filter(id -> !querem.contains(id)).toList();
        return new Resultado(criar, atualizar, apagar);
    }
}
