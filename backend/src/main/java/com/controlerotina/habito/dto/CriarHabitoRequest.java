package com.controlerotina.habito.dto;

import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.habito.entity.TipoHabito;
import com.controlerotina.tarefa.validation.DuracaoMinutosValida;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record CriarHabitoRequest(
        @NotBlank
        @Size(max = 120)
        String titulo,

        @Size(max = 2000)
        String descricao,

        @Nullable
        TipoHabito tipo,

        @Nullable
        @DuracaoMinutosValida
        Integer duracaoMinutos,

        @Nullable
        @Size(max = 30)
        String unidade,

        @Nullable
        Integer metaDiaria,

        @NotEmpty
        Set<DiaSemana> diasSemana,

        LocalTime horarioPreferencial,

        @Nullable
        List<Integer> lembretesMinutosAntes,

        List<UUID> tagIds,

        List<UUID> objetivoIds
) {
    public CriarHabitoRequest {
        if (titulo != null) {
            titulo = titulo.trim();
        }
        if (descricao != null && descricao.isBlank()) {
            descricao = null;
        } else if (descricao != null) {
            descricao = descricao.trim();
        }
        if (unidade != null) {
            unidade = unidade.trim();
        }
    }
}
