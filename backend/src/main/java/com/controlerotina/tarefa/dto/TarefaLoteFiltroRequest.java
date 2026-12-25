package com.controlerotina.tarefa.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import jakarta.validation.constraints.Size;

import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;

/** Filtro do lote: mesmos campos da listagem, todos opcionais no JSON. */
public record TarefaLoteFiltroRequest(
        @Nullable List<StatusTarefa> status,
        @Nullable List<Prioridade> prioridade,
        @Nullable Instant prazoDe,
        @Nullable Instant prazoAte,
        @Nullable Integer duracaoDe,
        @Nullable Integer duracaoAte,
        @Nullable Instant criadoDe,
        @Nullable Instant criadoAte,
        @Nullable Instant atualizadoDe,
        @Nullable Instant atualizadoAte,
        @Nullable Boolean incluirDeletadas,
        @Nullable Boolean somenteDeletadas,
        @Nullable UUID projetoId,
        @Nullable @Size(max = 100) List<UUID> tagIds,
        @Nullable UUID parentId,
        @Nullable Boolean somenteRaizes,
        @Nullable Boolean semPrazo,
        @Nullable Boolean semProjeto,
        @Nullable Boolean semTag,
        @Nullable Boolean bloqueada
) {
    public TarefaFiltro toFiltro() {
        return new TarefaFiltro(
                status,
                prioridade,
                prazoDe,
                prazoAte,
                duracaoDe,
                duracaoAte,
                criadoDe,
                criadoAte,
                atualizadoDe,
                atualizadoAte,
                Boolean.TRUE.equals(incluirDeletadas),
                Boolean.TRUE.equals(somenteDeletadas),
                projetoId,
                tagIds,
                parentId,
                Boolean.TRUE.equals(somenteRaizes),
                Boolean.TRUE.equals(semPrazo),
                Boolean.TRUE.equals(semProjeto),
                Boolean.TRUE.equals(semTag),
                bloqueada
        );
    }
}
