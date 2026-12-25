package com.controlerotina.tarefa.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.execucao.dto.ResultadoConclusao;
import com.controlerotina.shared.exception.RecorrenciaSemPrazoException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tag.dto.TagResumoResponse;
import com.controlerotina.tag.service.TagVinculoService;
import com.controlerotina.tarefa.dto.AcaoTarefaLote;
import com.controlerotina.tarefa.dto.AcoesTarefasLoteRequest;
import com.controlerotina.tarefa.dto.AtualizarTarefaRequest;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@Service
public class TarefaLoteItemService {

    private final TarefaService tarefaService;
    private final TarefaExecucaoAvulsaService execucaoAvulsaService;
    private final TarefaSlotAvulsoService slotAvulsoService;
    private final TagVinculoService tagVinculoService;
    private final TarefaRepository tarefaRepository;
    private final Clock clock;
    private final ApplicationEventPublisher eventos;

    public TarefaLoteItemService(
            TarefaService tarefaService,
            TarefaExecucaoAvulsaService execucaoAvulsaService,
            TarefaSlotAvulsoService slotAvulsoService,
            TagVinculoService tagVinculoService,
            TarefaRepository tarefaRepository,
            Clock clock,
            ApplicationEventPublisher eventos
    ) {
        this.tarefaService = tarefaService;
        this.execucaoAvulsaService = execucaoAvulsaService;
        this.slotAvulsoService = slotAvulsoService;
        this.tagVinculoService = tagVinculoService;
        this.tarefaRepository = tarefaRepository;
        this.clock = clock;
        this.eventos = eventos;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultadoItem aplicar(UUID usuarioId, UUID tarefaId, AcoesTarefasLoteRequest request) {
        Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(tarefaId, usuarioId)
                .orElseThrow(TarefaNaoEncontradaException::new);
        if (request.acao() != AcaoTarefaLote.RESTAURAR && tarefa.getDeletedAt() != null) {
            throw new TarefaNaoEncontradaException();
        }
        if (request.acao() == AcaoTarefaLote.RESTAURAR && tarefa.getDeletedAt() == null) {
            throw new TarefaNaoEncontradaException();
        }
        return switch (request.acao()) {
            case ALTERAR_PRAZO -> alterarPrazo(usuarioId, tarefa, request);
            case ALTERAR_PROJETO -> alterarProjeto(usuarioId, tarefa, request);
            case ADICIONAR_TAGS -> alterarTags(usuarioId, tarefa, request.tagIds(), true);
            case REMOVER_TAGS -> alterarTags(usuarioId, tarefa, request.tagIds(), false);
            case CONCLUIR -> concluir(usuarioId, tarefa);
            case EXCLUIR -> excluir(usuarioId, tarefa);
            case RESTAURAR -> restaurar(usuarioId, tarefa);
        };
    }

    private ResultadoItem alterarPrazo(UUID usuarioId, Tarefa tarefa, AcoesTarefasLoteRequest request) {
        if (Boolean.TRUE.equals(request.semPrazo())) {
            if (tarefa.getRecorrencia() != null) {
                throw new RecorrenciaSemPrazoException();
            }
            eventos.publishEvent(new TarefaAlteradaEvent(usuarioId));
            tarefa.limparPrazo(clock.instant());
            return ResultadoItem.ok(tarefa.getId(), tarefa.getTitulo());
        }
        tarefaService.atualizar(usuarioId, tarefa.getId(), patchPrazo(request.prazo()));
        return ResultadoItem.ok(tarefa.getId(), tarefa.getTitulo());
    }

    private ResultadoItem alterarProjeto(UUID usuarioId, Tarefa tarefa, AcoesTarefasLoteRequest request) {
        UUID projetoId = Boolean.TRUE.equals(request.semProjeto()) ? null : request.projetoId();
        tarefaService.atualizar(usuarioId, tarefa.getId(), patchProjeto(projetoId));
        return ResultadoItem.ok(tarefa.getId(), tarefa.getTitulo());
    }

    private ResultadoItem alterarTags(UUID usuarioId, Tarefa tarefa, List<UUID> tagIds, boolean adicionar) {
        tagVinculoService.exigirTagsDoUsuario(usuarioId, tagIds);
        Set<UUID> atuais = new LinkedHashSet<>();
        for (TagResumoResponse tag : tagVinculoService.listarTagsTarefa(tarefa.getId())) {
            atuais.add(tag.id());
        }
        if (adicionar) {
            atuais.addAll(tagIds);
        } else {
            atuais.removeAll(tagIds);
        }
        eventos.publishEvent(new TarefaAlteradaEvent(usuarioId));
        tagVinculoService.substituirTagsTarefa(usuarioId, tarefa.getId(), new ArrayList<>(atuais));
        return ResultadoItem.ok(tarefa.getId(), tarefa.getTitulo());
    }

    private ResultadoItem concluir(UUID usuarioId, Tarefa tarefa) {
        int restante = slotAvulsoService.restanteMinutos(usuarioId, tarefa);
        ResultadoConclusao resultado = execucaoAvulsaService.concluirDireto(
                usuarioId, tarefa.getId(), restante, null, null);
        int xp = resultado.xp() == null ? 0 : resultado.xp().ganhoNesteRequest();
        return ResultadoItem.okComXp(tarefa.getId(), tarefa.getTitulo(), xp);
    }

    private ResultadoItem excluir(UUID usuarioId, Tarefa tarefa) {
        List<UUID> cascata = new ArrayList<>();
        if (tarefa.getParentId() == null) {
            for (Tarefa filho : tarefaRepository.findByParentIdAndDeletedAtIsNull(tarefa.getId())) {
                cascata.add(filho.getId());
            }
        }
        tarefaService.excluir(usuarioId, tarefa.getId());
        List<UUID> excluidos = new ArrayList<>();
        excluidos.add(tarefa.getId());
        excluidos.addAll(cascata);
        return ResultadoItem.excluido(tarefa.getId(), tarefa.getTitulo(), excluidos);
    }

    private ResultadoItem restaurar(UUID usuarioId, Tarefa tarefa) {
        List<UUID> restaurados = idsRestauradosEmCascata(usuarioId, tarefa);
        tarefaService.restaurar(usuarioId, tarefa.getId());
        return ResultadoItem.restaurado(tarefa.getId(), tarefa.getTitulo(), restaurados);
    }

    private List<UUID> idsRestauradosEmCascata(UUID usuarioId, Tarefa tarefa) {
        List<UUID> restaurados = new ArrayList<>();
        restaurados.add(tarefa.getId());
        if (tarefa.getParentId() == null) {
            for (Tarefa filho : tarefaRepository.findByParentIdAndDeletedAtIsNotNull(tarefa.getId())) {
                restaurados.add(filho.getId());
            }
            return restaurados;
        }
        tarefaRepository.findByIdAndUsuarioId(tarefa.getParentId(), usuarioId)
                .filter(pai -> pai.getDeletedAt() != null)
                .ifPresent(pai -> restaurados.add(pai.getId()));
        return restaurados;
    }

    private static AtualizarTarefaRequest patchPrazo(Instant prazo) {
        return new AtualizarTarefaRequest(
                null, null, null, prazo, null, null,
                null, false, null, false, null, false, null, false, null, null);
    }

    private static AtualizarTarefaRequest patchProjeto(UUID projetoId) {
        return new AtualizarTarefaRequest(
                null, null, null, null, null, null,
                projetoId, true, null, false, null, false, null, false, null, null);
    }

    public record ResultadoItem(
            UUID id,
            String titulo,
            int xp,
            List<UUID> idsExcluidos,
            List<UUID> idsRestaurados
    ) {
        static ResultadoItem ok(UUID id, String titulo) {
            return new ResultadoItem(id, titulo, 0, List.of(), List.of());
        }

        static ResultadoItem okComXp(UUID id, String titulo, int xp) {
            return new ResultadoItem(id, titulo, xp, List.of(), List.of());
        }

        static ResultadoItem excluido(UUID id, String titulo, List<UUID> idsExcluidos) {
            return new ResultadoItem(id, titulo, 0, idsExcluidos, List.of());
        }

        static ResultadoItem restaurado(UUID id, String titulo, List<UUID> idsRestaurados) {
            return new ResultadoItem(id, titulo, 0, List.of(), idsRestaurados);
        }
    }
}
