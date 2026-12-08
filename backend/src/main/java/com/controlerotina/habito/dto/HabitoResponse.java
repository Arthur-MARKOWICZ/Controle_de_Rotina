package com.controlerotina.habito.dto;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.entity.TipoHabito;
import com.controlerotina.objetivo.dto.ObjetivoResumoResponse;
import com.controlerotina.tag.dto.TagResumoResponse;

public record HabitoResponse(
        UUID id,
        String titulo,
        @Nullable String descricao,
        TipoHabito tipo,
        @Nullable Integer duracaoMinutos,
        @Nullable String unidade,
        @Nullable Integer metaDiaria,
        Set<DiaSemana> diasSemana,
        @Nullable LocalTime horarioPreferencial,
        List<Integer> lembretesMinutosAntes,
        StatusHabito status,
        int streakAtual,
        int melhorStreak,
        int ordem,
        List<TagResumoResponse> tags,
        @Nullable Integer tagMatchScore,
        Instant createdAt,
        Instant updatedAt,
        @Nullable Instant deletedAt,
        boolean deletada,
        List<ObjetivoResumoResponse> objetivos
) {
    public static HabitoResponse from(Habito habito) {
        return from(habito, List.of(), null);
    }

    public static HabitoResponse from(
            Habito habito,
            List<TagResumoResponse> tags,
            Integer tagMatchScore
    ) {
        return from(habito, tags, tagMatchScore, List.of());
    }

    public static HabitoResponse from(
            Habito habito,
            List<TagResumoResponse> tags,
            Integer tagMatchScore,
            List<ObjetivoResumoResponse> objetivos
    ) {
        List<TagResumoResponse> tagsSafe = tags == null ? List.of() : List.copyOf(tags);
        List<ObjetivoResumoResponse> objetivosSafe = objetivos == null ? List.of() : List.copyOf(objetivos);
        return new HabitoResponse(
                habito.getId(),
                habito.getTitulo(),
                habito.getDescricao(),
                habito.getTipo(),
                habito.getDuracaoMinutos(),
                habito.getUnidade(),
                habito.getMetaDiaria(),
                habito.getDiasSemana(),
                habito.getHorarioPreferencial(),
                habito.getLembretesMinutosAntes(),
                habito.getStatus(),
                habito.getStreakAtual(),
                habito.getMelhorStreak(),
                habito.getOrdem(),
                tagsSafe,
                tagMatchScore,
                habito.getCreatedAt(),
                habito.getUpdatedAt(),
                habito.getDeletedAt(),
                habito.isDeletado(),
                objetivosSafe
        );
    }
}
