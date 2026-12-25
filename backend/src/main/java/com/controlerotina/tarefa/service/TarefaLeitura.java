package com.controlerotina.tarefa.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.pendencia.dto.EsperasDeOrigem;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.objetivo.dto.ObjetivoResumoResponse;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.tag.dto.TagResumoResponse;
import com.controlerotina.tag.service.TagVinculoService;
import com.controlerotina.tarefa.dto.TarefaFiltro;
import com.controlerotina.tarefa.dto.TarefaResponse;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.tarefa.repository.TarefaSpecs;

/** Montagem de resposta e listagem; as transações ficam em {@link TarefaService}. */
class TarefaLeitura {

    private final TarefaRepository tarefaRepository;
    private final ProjetoRepository projetoRepository;
    private final ExecucaoRepository execucaoRepository;
    private final TagVinculoService tagVinculoService;
    private final ObjetivoVinculoService objetivoVinculoService;
    private final EsperaService esperaService;

    TarefaLeitura(
            TarefaRepository tarefaRepository,
            ProjetoRepository projetoRepository,
            ExecucaoRepository execucaoRepository,
            TagVinculoService tagVinculoService,
            ObjetivoVinculoService objetivoVinculoService,
            EsperaService esperaService
    ) {
        this.tarefaRepository = tarefaRepository;
        this.projetoRepository = projetoRepository;
        this.execucaoRepository = execucaoRepository;
        this.tagVinculoService = tagVinculoService;
        this.objetivoVinculoService = objetivoVinculoService;
        this.esperaService = esperaService;
    }

    Page<TarefaResponse> listar(UUID usuarioId, TarefaFiltro filtro, Pageable pageable) {
        List<UUID> tagIds = tagIdsDoFiltro(filtro);
        Specification<Tarefa> spec = specDoFiltro(usuarioId, filtro);

        Page<Tarefa> page = tarefaRepository.findAll(spec, pageable);
        Map<UUID, String> nomes = carregarNomesProjetos(page.getContent());
        Map<UUID, Integer> restantes = carregarRestantes(usuarioId, page.getContent());
        List<UUID> idsDaPagina = page.getContent().stream().map(Tarefa::getId).toList();
        Map<UUID, List<TagResumoResponse>> tagsPorTarefa = tagVinculoService.mapearTagsPorTarefa(idsDaPagina);
        Map<UUID, List<ObjetivoResumoResponse>> objetivosPorTarefa =
                objetivoVinculoService.mapearObjetivosPorTarefa(idsDaPagina);
        Map<UUID, String> titulosPais = carregarTitulosPais(page.getContent());
        Set<UUID> idsComFilhos = carregarIdsComFilhos(page.getContent());
        EsperasDeOrigem esperas = esperaService.enriquecerTarefas(usuarioId, page.getContent());

        List<TarefaResponse> conteudo = new ArrayList<>();
        for (Tarefa t : page.getContent()) {
            List<TagResumoResponse> tags = tagsPorTarefa.getOrDefault(t.getId(), List.of());
            Integer score = tagIds.isEmpty()
                    ? null
                    : TagVinculoService.matchScore(
                            tags.stream().map(TagResumoResponse::id).toList(),
                            tagIds
                    );
            conteudo.add(TarefaResponse.from(
                    t,
                    t.getProjetoId() == null ? null : nomes.get(t.getProjetoId()),
                    restantes.getOrDefault(t.getId(), t.getDuracaoMinutos()),
                    tags,
                    score,
                    t.getParentId() == null ? null : titulosPais.get(t.getParentId()),
                    idsComFilhos.contains(t.getId()),
                    esperas.de(t.getId()),
                    esperas.bloqueada(t.getId()),
                    objetivosPorTarefa.getOrDefault(t.getId(), List.of())
            ));
        }

        if (tagIds.size() >= 2) {
            conteudo.sort(Comparator
                    .comparing((TarefaResponse r) -> r.tagMatchScore() == null ? 0 : r.tagMatchScore())
                    .reversed());
        }

        return new PageImpl<>(conteudo, pageable, page.getTotalElements());
    }

    List<UUID> listarIds(UUID usuarioId, TarefaFiltro filtro) {
        return tarefaRepository.findAll(specDoFiltro(usuarioId, filtro), PageRequest.of(0, 501)).stream()
                .map(Tarefa::getId)
                .toList();
    }

    private Specification<Tarefa> specDoFiltro(UUID usuarioId, TarefaFiltro filtro) {
        List<UUID> tagIds = tagIdsDoFiltro(filtro);
        Specification<Tarefa> spec = Specification.allOf(
                TarefaSpecs.doUsuario(usuarioId),
                TarefaSpecs.comStatus(filtro.status()),
                TarefaSpecs.comPrioridade(filtro.prioridade()),
                TarefaSpecs.prazoEntre(
                        filtro.semPrazo() ? null : filtro.prazoDe(),
                        filtro.semPrazo() ? null : filtro.prazoAte()
                ),
                TarefaSpecs.duracaoEntre(filtro.duracaoDe(), filtro.duracaoAte()),
                TarefaSpecs.criadoEntre(filtro.criadoDe(), filtro.criadoAte()),
                TarefaSpecs.atualizadoEntre(filtro.atualizadoDe(), filtro.atualizadoAte()),
                TarefaSpecs.filtroDelecao(filtro.incluirDeletadas(), filtro.somenteDeletadas()),
                TarefaSpecs.comProjetoId(filtro.semProjeto() ? null : filtro.projetoId()),
                TarefaSpecs.comAlgumaTag(tagIds),
                TarefaSpecs.comParentId(filtro.parentId()),
                TarefaSpecs.somenteRaizes(filtro.somenteRaizes()),
                TarefaSpecs.semPrazo(filtro.semPrazo()),
                TarefaSpecs.semProjeto(filtro.semProjeto()),
                TarefaSpecs.semTag(filtro.semTag())
        );
        if (filtro.bloqueada() != null) {
            spec = spec.and(filtroBloqueio(usuarioId, spec, filtro.bloqueada()));
        }
        return spec;
    }

    private static List<UUID> tagIdsDoFiltro(TarefaFiltro filtro) {
        return filtro.semTag() || filtro.tagIds() == null
                ? List.of()
                : filtro.tagIds().stream().filter(Objects::nonNull).distinct().toList();
    }

    /**
     * O bloqueio é calculado em memória pelo {@link EsperaService}; para paginar certo,
     * resolve os ids bloqueados sobre todas as tarefas do filtro base e filtra por id.
     */
    private Specification<Tarefa> filtroBloqueio(
            UUID usuarioId,
            Specification<Tarefa> base,
            boolean bloqueada
    ) {
        List<Tarefa> candidatas = tarefaRepository.findAll(base);
        Set<UUID> ids = candidatas.isEmpty()
                ? Set.of()
                : esperaService.idsTarefasBloqueadas(usuarioId, candidatas);
        return bloqueada ? TarefaSpecs.comIds(ids) : TarefaSpecs.semIds(ids);
    }

    TarefaResponse toResponse(
            UUID usuarioId,
            Tarefa tarefa,
            List<TagResumoResponse> tags,
            List<ObjetivoResumoResponse> objetivos
    ) {
        EsperasDeOrigem esperas = esperaService.enriquecerTarefas(usuarioId, List.of(tarefa));
        return TarefaResponse.from(
                tarefa,
                nomeDoProjeto(tarefa.getProjetoId()),
                restanteDe(usuarioId, tarefa),
                tags,
                null,
                tituloDoPai(tarefa.getParentId()),
                tarefaRepository.existsByParentIdAndDeletedAtIsNull(tarefa.getId()),
                esperas.de(tarefa.getId()),
                esperas.bloqueada(tarefa.getId()),
                objetivos
        );
    }

    private String tituloDoPai(UUID parentId) {
        if (parentId == null) {
            return null;
        }
        return tarefaRepository.findById(parentId).map(Tarefa::getTitulo).orElse(null);
    }

    private Map<UUID, String> carregarTitulosPais(List<Tarefa> tarefas) {
        Set<UUID> ids = tarefas.stream()
                .map(Tarefa::getParentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return tarefaRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Tarefa::getId, Tarefa::getTitulo));
    }

    private Set<UUID> carregarIdsComFilhos(List<Tarefa> tarefas) {
        Set<UUID> ids = tarefas.stream().map(Tarefa::getId).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Set.of();
        }
        return tarefaRepository.findParentIdsComFilhosNaoDeletados(ids);
    }

    private Map<UUID, String> carregarNomesProjetos(java.util.List<Tarefa> tarefas) {
        Set<UUID> ids = tarefas.stream()
                .map(Tarefa::getProjetoId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return projetoRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Projeto::getId, Projeto::getNome));
    }

    String nomeDoProjeto(UUID projetoId) {
        if (projetoId == null) {
            return null;
        }
        return projetoRepository.findById(projetoId).map(Projeto::getNome).orElse(null);
    }

    private Map<UUID, Integer> carregarRestantes(UUID usuarioId, List<Tarefa> tarefas) {
        if (tarefas.isEmpty()) {
            return Map.of();
        }
        Set<UUID> ids = tarefas.stream().map(Tarefa::getId).collect(Collectors.toSet());
        Map<UUID, Long> concluidos = new HashMap<>();
        for (Object[] linha : execucaoRepository.somarDuracaoMinutosPorTarefasEStatus(
                ids, usuarioId, StatusExecucao.CONCLUIDO)) {
            concluidos.put((UUID) linha[0], ((Number) linha[1]).longValue());
        }
        Map<UUID, Integer> restantes = new HashMap<>();
        for (Tarefa t : tarefas) {
            long feito = concluidos.getOrDefault(t.getId(), 0L);
            restantes.put(t.getId(), Math.max(0, t.getDuracaoMinutos() - (int) feito));
        }
        return restantes;
    }

    private int restanteDe(UUID usuarioId, Tarefa tarefa) {
        long feito = execucaoRepository.somarDuracaoMinutosPorTarefaEStatus(
                tarefa.getId(), usuarioId, StatusExecucao.CONCLUIDO);
        return Math.max(0, tarefa.getDuracaoMinutos() - (int) feito);
    }
}
