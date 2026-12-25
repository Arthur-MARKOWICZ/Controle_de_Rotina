package com.controlerotina.tarefa.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.ErrorResponseException;

import com.controlerotina.shared.exception.LoteTarefasInvalidoException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tarefa.dto.AcaoTarefaLote;
import com.controlerotina.tarefa.dto.AcoesTarefasLoteRequest;
import com.controlerotina.tarefa.dto.AcoesTarefasLoteResponse;
import com.controlerotina.tarefa.dto.TarefaFiltro;
import com.controlerotina.tarefa.dto.TarefaLoteFalhaResponse;
import com.controlerotina.tarefa.dto.TarefaLoteItemResponse;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.tarefa.service.TarefaLoteItemService.ResultadoItem;

@Service
public class TarefaLoteService {

    static final int LIMITE = 500;

    private final TarefaService tarefaService;
    private final TarefaLoteItemService itemService;
    private final TarefaRepository tarefaRepository;

    public TarefaLoteService(
            TarefaService tarefaService,
            TarefaLoteItemService itemService,
            TarefaRepository tarefaRepository
    ) {
        this.tarefaService = tarefaService;
        this.itemService = itemService;
        this.tarefaRepository = tarefaRepository;
    }

    public AcoesTarefasLoteResponse aplicar(UUID usuarioId, AcoesTarefasLoteRequest request) {
        validarPedido(request);
        List<UUID> ids = resolverIds(usuarioId, request);
        if (request.acao() == AcaoTarefaLote.EXCLUIR || request.acao() == AcaoTarefaLote.RESTAURAR) {
            ids = ordenarPaisPrimeiro(usuarioId, ids);
        }

        List<TarefaLoteItemResponse> aplicadas = new ArrayList<>();
        List<TarefaLoteFalhaResponse> falhas = new ArrayList<>();
        LinkedHashSet<UUID> idsExcluidos = new LinkedHashSet<>();
        Set<UUID> jaAplicados = new LinkedHashSet<>();
        int xpTotal = 0;

        for (UUID id : ids) {
            if (jaAplicados.contains(id)) {
                aplicadas.add(itemAplicado(usuarioId, id));
                continue;
            }
            try {
                ResultadoItem resultado = itemService.aplicar(usuarioId, id, request);
                aplicadas.add(new TarefaLoteItemResponse(resultado.id(), resultado.titulo()));
                jaAplicados.add(id);
                xpTotal += resultado.xp();
                for (UUID excluido : resultado.idsExcluidos()) {
                    idsExcluidos.add(excluido);
                    jaAplicados.add(excluido);
                }
            } catch (RuntimeException ex) {
                if (jaResolvidoPorCascata(usuarioId, id, request.acao())) {
                    aplicadas.add(itemAplicado(usuarioId, id));
                    jaAplicados.add(id);
                    if (request.acao() == AcaoTarefaLote.EXCLUIR) {
                        idsExcluidos.add(id);
                    }
                    continue;
                }
                falhas.add(falhaDe(usuarioId, id, ex));
            }
        }

        Integer xp = request.acao() == AcaoTarefaLote.CONCLUIR ? xpTotal : null;
        return new AcoesTarefasLoteResponse(aplicadas, falhas, List.copyOf(idsExcluidos), xp);
    }

    private void validarPedido(AcoesTarefasLoteRequest request) {
        boolean temIds = request.ids() != null && !request.ids().isEmpty();
        boolean temFiltro = request.filtro() != null;
        if (temIds == temFiltro) {
            throw new LoteTarefasInvalidoException("Informe ids ou filtro, nunca os dois nem nenhum.");
        }
        if (temIds && request.ids().size() > LIMITE) {
            throw new LoteTarefasInvalidoException("O lote aceita no máximo 500 tarefas.");
        }
        switch (request.acao()) {
            case ALTERAR_PRAZO -> {
                boolean semPrazo = Boolean.TRUE.equals(request.semPrazo());
                if (semPrazo == (request.prazo() != null)) {
                    throw new LoteTarefasInvalidoException("Informe prazo ou semPrazo.");
                }
            }
            case ALTERAR_PROJETO -> {
                boolean semProjeto = Boolean.TRUE.equals(request.semProjeto());
                if (semProjeto == (request.projetoId() != null)) {
                    throw new LoteTarefasInvalidoException("Informe projetoId ou semProjeto.");
                }
            }
            case ADICIONAR_TAGS, REMOVER_TAGS -> {
                if (request.tagIds() == null || request.tagIds().isEmpty()) {
                    throw new LoteTarefasInvalidoException("Informe ao menos uma tag.");
                }
            }
            default -> {
            }
        }
    }

    private List<UUID> resolverIds(UUID usuarioId, AcoesTarefasLoteRequest request) {
        if (request.ids() != null && !request.ids().isEmpty()) {
            return request.ids().stream().distinct().toList();
        }
        TarefaFiltro filtro = request.filtro().toFiltro();
        List<UUID> ids = tarefaService.listarIdsDoFiltro(usuarioId, filtro);
        if (ids.size() > LIMITE) {
            throw new LoteTarefasInvalidoException("O filtro seleciona mais de 500 tarefas.");
        }
        return ids;
    }

    private List<UUID> ordenarPaisPrimeiro(UUID usuarioId, List<UUID> ids) {
        List<UUID> pais = new ArrayList<>();
        List<UUID> filhos = new ArrayList<>();
        for (UUID id : ids) {
            Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(id, usuarioId).orElse(null);
            if (tarefa != null && tarefa.getParentId() != null) {
                filhos.add(id);
            } else {
                pais.add(id);
            }
        }
        pais.addAll(filhos);
        return pais;
    }

    private boolean jaResolvidoPorCascata(UUID usuarioId, UUID id, AcaoTarefaLote acao) {
        Tarefa tarefa = tarefaRepository.findByIdAndUsuarioId(id, usuarioId).orElse(null);
        if (tarefa == null) {
            return false;
        }
        if (acao == AcaoTarefaLote.EXCLUIR) {
            return tarefa.getDeletedAt() != null;
        }
        if (acao == AcaoTarefaLote.RESTAURAR) {
            return tarefa.getDeletedAt() == null;
        }
        return false;
    }

    private TarefaLoteItemResponse itemAplicado(UUID usuarioId, UUID id) {
        String titulo = tarefaRepository.findByIdAndUsuarioId(id, usuarioId)
                .map(Tarefa::getTitulo)
                .orElse(null);
        return new TarefaLoteItemResponse(id, titulo);
    }

    private TarefaLoteFalhaResponse falhaDe(UUID usuarioId, UUID id, RuntimeException ex) {
        String titulo = tarefaRepository.findByIdAndUsuarioId(id, usuarioId)
                .map(Tarefa::getTitulo)
                .orElse(null);
        return new TarefaLoteFalhaResponse(id, titulo, motivoDe(ex));
    }

    private static String motivoDe(RuntimeException ex) {
        if (ex instanceof ErrorResponseException erro && erro.getBody().getTitle() != null) {
            String detail = erro.getBody().getDetail();
            return detail == null || detail.isBlank()
                    ? erro.getBody().getTitle()
                    : erro.getBody().getTitle() + ": " + detail;
        }
        if (ex instanceof TarefaNaoEncontradaException) {
            return "Tarefa não encontrada";
        }
        return "Não foi possível aplicar a ação nesta tarefa.";
    }
}
