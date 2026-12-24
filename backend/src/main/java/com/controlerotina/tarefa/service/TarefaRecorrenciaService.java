package com.controlerotina.tarefa.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.planner.service.PropostaGeracaoService;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.tag.entity.TarefaTag;
import com.controlerotina.tag.repository.TarefaTagRepository;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

/** Cria a próxima ocorrência de uma tarefa recorrente, dentro da transação que encerrou a atual. */
@Service
public class TarefaRecorrenciaService {

    private final TarefaRepository tarefaRepository;
    private final ProjetoRepository projetoRepository;
    private final TarefaTagRepository tarefaTagRepository;
    private final PropostaGeracaoService propostaGeracaoService;
    private final Clock clock;
    private final ApplicationEventPublisher eventos;

    public TarefaRecorrenciaService(
            TarefaRepository tarefaRepository,
            ProjetoRepository projetoRepository,
            TarefaTagRepository tarefaTagRepository,
            PropostaGeracaoService propostaGeracaoService,
            Clock clock,
            ApplicationEventPublisher eventos
    ) {
        this.tarefaRepository = tarefaRepository;
        this.projetoRepository = projetoRepository;
        this.tarefaTagRepository = tarefaTagRepository;
        this.propostaGeracaoService = propostaGeracaoService;
        this.clock = clock;
        this.eventos = eventos;
    }

    /** Sem efeito em tarefa sem regra, subtarefa, excluída ou que já tem sucessora. */
    @Transactional
    public void gerarProxima(Tarefa origem) {
        if (origem.getRecorrencia() == null || origem.getParentId() != null || origem.getDeletedAt() != null) {
            return;
        }
        tarefaRepository.travar(origem.getId());
        if (tarefaRepository.existsByRecorrenciaAnteriorId(origem.getId())) {
            return;
        }
        Instant agora = clock.instant();
        int diaMes = origem.getRecorrenciaDiaMes();
        Instant prazo = origem.getRecorrencia().proximoPrazo(origem.getPrazo(), diaMes, agora);
        List<Tarefa> filhos = origem.isRecorrenciaCopiarSubtarefas()
                ? tarefaRepository.findByParentIdAndDeletedAtIsNullOrderByOrdemAscCreatedAtAsc(origem.getId())
                : List.of();
        int duracao = filhos.isEmpty()
                ? origem.getDuracaoMinutos()
                : filhos.stream().mapToInt(Tarefa::getDuracaoMinutos).sum();

        Tarefa proxima = copia(origem, prazo, duracao, agora);
        proxima.definirRecorrencia(origem.getRecorrencia(), origem.isRecorrenciaCopiarSubtarefas(), diaMes);
        proxima.definirRecorrenciaAnterior(origem.getId());
        proxima.definirOrdem(tarefaRepository.findMaxOrdemIrmaos(origem.getUsuarioId(), null) + 1, agora);
        UUID proximaId = salvar(origem, proxima);

        for (int i = 0; i < filhos.size(); i++) {
            Tarefa filho = copia(filhos.get(i), null, filhos.get(i).getDuracaoMinutos(), agora);
            filho.definirParentId(proximaId);
            filho.definirOrdem(i, agora);
            salvar(filhos.get(i), filho);
        }
        tarefaRepository.flush();
        propostaGeracaoService.gerarSeTarefaNaJanelaAprovada(origem.getUsuarioId(), prazo);
        eventos.publishEvent(new TarefaAlteradaEvent(origem.getUsuarioId()));
    }

    /** Só o conteúdo: sem vínculo de issue, objetivos, esperas, execuções nem XP. */
    private Tarefa copia(Tarefa origem, Instant prazo, int duracaoMinutos, Instant agora) {
        Tarefa copia = new Tarefa(
                UUID.randomUUID(), origem.getUsuarioId(), origem.getTitulo(), origem.getDescricao(),
                origem.getPrioridade(), prazo, StatusTarefa.PENDENTE, duracaoMinutos, agora, agora);
        UUID projetoId = origem.getProjetoId();
        if (projetoId != null && projetoRepository.findByIdAndUsuarioId(projetoId, origem.getUsuarioId())
                .filter(p -> p.getStatus() != StatusProjeto.ARQUIVADO)
                .isPresent()) {
            copia.definirProjetoId(projetoId, agora);
        }
        return copia;
    }

    private UUID salvar(Tarefa origem, Tarefa copia) {
        UUID id = tarefaRepository.save(copia).getId();
        // saveAll direto: substituirTagsTarefa limpa o contexto e perderia as mudanças ainda não gravadas.
        tarefaTagRepository.saveAll(tarefaTagRepository.findByTarefaId(origem.getId()).stream()
                .map(vinculo -> new TarefaTag(id, vinculo.getTagId()))
                .toList());
        TarefaCriadaEvent.publicar(eventos, copia.getUsuarioId(), id);
        return id;
    }
}
