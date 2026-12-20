package com.controlerotina.integracao.github.service;

import java.time.Instant;
import java.util.UUID;

import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;

/** Monta a tarefa já vinculada a uma issue; compartilhada pela aceitação de sugestão e pelo modo automático. */
final class TarefaGithubFactory {

    static final Prioridade PRIORIDADE_DEFAULT = Prioridade.MEDIA;
    static final int DURACAO_MINUTOS_DEFAULT = 30;

    private TarefaGithubFactory() {
    }

    static Tarefa vinculada(
            UUID usuarioId,
            UUID projetoId,
            String titulo,
            String corpo,
            Prioridade prioridade,
            int duracaoMinutos,
            int ordem,
            String repo,
            int numero,
            String url,
            long issueId,
            Instant agora
    ) {
        Tarefa tarefa = new Tarefa(
                UUID.randomUUID(), usuarioId, titulo, corpo, prioridade, null,
                StatusTarefa.PENDENTE, duracaoMinutos, agora, agora);
        tarefa.definirProjetoId(projetoId, agora);
        tarefa.definirOrdem(ordem, agora);
        tarefa.vincularIssueGithub(repo, numero, url, issueId, agora);
        return tarefa;
    }
}
