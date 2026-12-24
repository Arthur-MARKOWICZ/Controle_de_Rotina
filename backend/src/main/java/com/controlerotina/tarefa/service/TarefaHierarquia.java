package com.controlerotina.tarefa.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.controlerotina.decidir.repository.ItemDecidirRepository;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.pendencia.entity.TipoRecursoEspera;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.shared.exception.PaiComBlocoConcluidoException;
import com.controlerotina.shared.exception.SubtarefaNivelInvalidoException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

/** Regras entre tarefa pai e filhas; roda dentro da transação de {@link TarefaService}. */
class TarefaHierarquia {

    private final TarefaRepository tarefaRepository;
    private final ExecucaoRepository execucaoRepository;
    private final ItemDecidirRepository itemDecidirRepository;
    private final EsperaService esperaService;
    private final TarefaRecorrenciaService recorrenciaService;
    private final Clock clock;

    TarefaHierarquia(
            TarefaRepository tarefaRepository,
            ExecucaoRepository execucaoRepository,
            ItemDecidirRepository itemDecidirRepository,
            EsperaService esperaService,
            TarefaRecorrenciaService recorrenciaService,
            Clock clock
    ) {
        this.tarefaRepository = tarefaRepository;
        this.execucaoRepository = execucaoRepository;
        this.itemDecidirRepository = itemDecidirRepository;
        this.esperaService = esperaService;
        this.recorrenciaService = recorrenciaService;
        this.clock = clock;
    }

    void recomputarDuracaoPaiPorId(UUID parentId) {
        tarefaRepository.findById(parentId).ifPresent(this::recomputarDuracaoPai);
    }

    void recomputarDuracaoPai(Tarefa pai) {
        long soma = tarefaRepository.somarDuracaoFilhosNaoDeletados(pai.getId());
        if (soma == 0) {
            return;
        }
        pai.atualizar(null, null, null, null, null, (int) soma, clock.instant());
    }

    void aplicarCascataDeStatus(Tarefa tarefa, StatusTarefa statusSolicitado, Instant agora) {
        if (statusSolicitado == null) {
            return;
        }
        if (tarefa.getParentId() == null) {
            if (statusSolicitado == StatusTarefa.FINALIZADA || statusSolicitado == StatusTarefa.CANCELADA) {
                for (Tarefa filho : tarefaRepository.findByParentIdAndDeletedAtIsNull(tarefa.getId())) {
                    filho.atualizar(null, null, null, null, statusSolicitado, null, agora);
                }
            }
            return;
        }
        if (statusAberto(statusSolicitado)) {
            reabrirPaiSeFinalizada(tarefa.getParentId(), agora);
            return;
        }
        if (statusSolicitado == StatusTarefa.FINALIZADA) {
            tarefaRepository.flush();
            finalizarPaiSeTodosFilhosFinalizados(tarefa.getParentId(), agora);
        }
    }

    private void reabrirPaiSeFinalizada(UUID parentId, Instant agora) {
        Tarefa pai = tarefaRepository.findById(parentId).orElse(null);
        if (pai == null || pai.getDeletedAt() != null || pai.getStatus() != StatusTarefa.FINALIZADA) {
            return;
        }
        pai.atualizar(null, null, null, null, StatusTarefa.PENDENTE, null, agora);
    }

    private void finalizarPaiSeTodosFilhosFinalizados(UUID parentId, Instant agora) {
        if (tarefaRepository.existsByParentIdAndDeletedAtIsNullAndStatusNot(parentId, StatusTarefa.FINALIZADA)) {
            return;
        }
        Tarefa pai = tarefaRepository.findById(parentId).orElse(null);
        if (pai == null || pai.getDeletedAt() != null || pai.getStatus() == StatusTarefa.FINALIZADA) {
            return;
        }
        pai.atualizar(null, null, null, null, StatusTarefa.FINALIZADA, null, agora);
        recorrenciaService.gerarProxima(pai);
    }

    void excluirFilhosAtivos(UUID usuarioId, UUID parentId, Instant agora) {
        List<Tarefa> filhos = tarefaRepository.findByParentIdAndDeletedAtIsNull(parentId);
        for (Tarefa filho : filhos) {
            filho.softDelete(agora);
            esperaService.apagarPorRecurso(usuarioId, TipoRecursoEspera.TAREFA, filho.getId());
        }
        tarefaRepository.flush();
        for (Tarefa filho : filhos) {
            itemDecidirRepository.reabrirPorTarefa(usuarioId, filho.getId(), agora);
        }
    }

    void restaurarFilhosDeletados(UUID parentId, Instant agora) {
        for (Tarefa filho : tarefaRepository.findByParentIdAndDeletedAtIsNotNull(parentId)) {
            filho.restore(agora);
        }
    }

    void restaurarPaiSeDeletado(UUID parentId, Instant agora) {
        Tarefa pai = tarefaRepository.findById(parentId).orElse(null);
        if (pai == null || pai.getDeletedAt() == null) {
            return;
        }
        pai.restore(agora);
    }

    private static boolean statusAberto(StatusTarefa status) {
        return status == StatusTarefa.PENDENTE
                || status == StatusTarefa.EM_PROGRESSO
                || status == StatusTarefa.ATRASADA;
    }

    Tarefa carregarPaiParaSubtarefa(UUID usuarioId, UUID parentId) {
        Tarefa pai = tarefaRepository.findByIdAndUsuarioId(parentId, usuarioId)
                .orElseThrow(TarefaNaoEncontradaException::new);
        if (pai.getDeletedAt() != null) {
            throw new TarefaNaoEncontradaException();
        }
        if (pai.getParentId() != null) {
            throw new SubtarefaNivelInvalidoException();
        }
        if (execucaoRepository.existsPorTarefaEStatus(pai.getId(), StatusExecucao.CONCLUIDO)) {
            throw new PaiComBlocoConcluidoException();
        }
        return pai;
    }
}
