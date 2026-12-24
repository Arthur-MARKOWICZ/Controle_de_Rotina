package com.controlerotina.execucao.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.controlerotina.execucao.dto.BlocoExecucaoResponse;
import com.controlerotina.execucao.dto.EstadoPausa;
import com.controlerotina.execucao.dto.ExecucaoResponse;
import com.controlerotina.execucao.dto.ExecucoesDoDiaResponse;
import com.controlerotina.execucao.dto.ItemExecucaoResponse;
import com.controlerotina.execucao.dto.PlanoAprovadoResumoResponse;
import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.execucao.entity.ExecucaoPausa;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoPausaRepository;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.planner.dto.HabitoResumoResponse;
import com.controlerotina.pendencia.dto.EsperasDeOrigem;
import com.controlerotina.pendencia.service.EsperaService;
import com.controlerotina.planner.dto.TarefaResumoResponse;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.HabitoNaoEncontradoException;
import com.controlerotina.shared.exception.TarefaNaoEncontradaException;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.xp.XpMotor;

/** Leitura das execuções; as transações ficam em {@link ExecucaoService}. */
class ExecucaoConsulta {

    private static final List<StatusPlano> STATUS_CORRENTE = List.of(
            StatusPlano.RASCUNHO,
            StatusPlano.APROVADO
    );

    private final ExecucaoRepository execucaoRepository;
    private final ExecucaoPausaRepository pausaRepository;
    private final BlocoPlanoRepository blocoPlanoRepository;
    private final PlanoRepository planoRepository;
    private final TarefaRepository tarefaRepository;
    private final HabitoRepository habitoRepository;
    private final ProjetoRepository projetoRepository;
    private final EsperaService esperaService;
    private final Clock clock;

    ExecucaoConsulta(
            ExecucaoRepository execucaoRepository,
            ExecucaoPausaRepository pausaRepository,
            BlocoPlanoRepository blocoPlanoRepository,
            PlanoRepository planoRepository,
            TarefaRepository tarefaRepository,
            HabitoRepository habitoRepository,
            ProjetoRepository projetoRepository,
            EsperaService esperaService,
            Clock clock
    ) {
        this.execucaoRepository = execucaoRepository;
        this.pausaRepository = pausaRepository;
        this.blocoPlanoRepository = blocoPlanoRepository;
        this.planoRepository = planoRepository;
        this.tarefaRepository = tarefaRepository;
        this.habitoRepository = habitoRepository;
        this.projetoRepository = projetoRepository;
        this.esperaService = esperaService;
        this.clock = clock;
    }

    ExecucoesDoDiaResponse listar(UUID usuarioId, LocalDate data) {
        LocalDate dataConsulta = data != null
                ? data
                : LocalDate.now(clock.withZone(PeriodoBRT.ZONE));

        Plano corrente = planoRepository
                .findFirstByUsuarioIdAndDataAndStatusInOrderByVersaoDesc(
                        usuarioId, dataConsulta, STATUS_CORRENTE)
                .orElse(null);

        // Corrente = maior versão RASCUNHO/APROVADO; só lista se essa corrente estiver APROVADO.
        if (corrente == null || corrente.getStatus() != StatusPlano.APROVADO) {
            return new ExecucoesDoDiaResponse(null, List.of());
        }

        List<BlocoPlano> blocos = blocoPlanoRepository.findByPlanoIdOrderByOrdemAsc(corrente.getId());
        Set<UUID> tarefaIds = blocos.stream()
                .map(BlocoPlano::getTarefaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<UUID> habitoIds = blocos.stream()
                .map(BlocoPlano::getHabitoId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, Tarefa> tarefas = tarefaIds.isEmpty()
                ? Map.of()
                : tarefaRepository.findAllById(tarefaIds).stream()
                        .collect(Collectors.toMap(Tarefa::getId, Function.identity()));
        Map<UUID, Habito> habitos = habitoIds.isEmpty()
                ? Map.of()
                : habitoRepository.findAllById(habitoIds).stream()
                        .collect(Collectors.toMap(Habito::getId, Function.identity()));

        Map<UUID, Execucao> execucoes = blocos.isEmpty()
                ? Map.of()
                : execucaoRepository
                        .findByUsuarioIdAndBlocoPlanoIdIn(
                                usuarioId,
                                blocos.stream().map(BlocoPlano::getId).toList()
                        ).stream()
                        .collect(Collectors.toMap(Execucao::getBlocoPlanoId, Function.identity()));

        Set<UUID> projetoIds = tarefas.values().stream()
                .map(Tarefa::getProjetoId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> nomesProjeto = projetoIds.isEmpty()
                ? Map.of()
                : projetoRepository.findAllById(projetoIds).stream()
                        .collect(Collectors.toMap(Projeto::getId, Projeto::getNome));

        EsperasDeOrigem esperas = esperaService.enriquecerTarefas(usuarioId, tarefas.values());
        Map<UUID, EstadoPausa> pausas = estadosPausa(execucoes.values());

        List<ItemExecucaoResponse> itens = blocos.stream()
                .map(bloco -> mapearItem(bloco, tarefas, habitos, nomesProjeto, execucoes, esperas, pausas))
                .toList();

        return new ExecucoesDoDiaResponse(
                PlanoAprovadoResumoResponse.from(corrente),
                itens
        );
    }

    /**
     * Sessão em andamento do usuário, em qualquer tipo de plano e sem filtro de data.
     * Ignora execuções cujo plano não aceita mais concluir/abortar (ex.: aprovado substituído).
     */
    Optional<ItemExecucaoResponse> buscarAtiva(UUID usuarioId) {
        List<Execucao> emAndamento = execucaoRepository.findByUsuarioIdAndStatusOrderByIniciadoEmDesc(
                usuarioId, StatusExecucao.EM_ANDAMENTO);
        if (emAndamento.isEmpty()) {
            return Optional.empty();
        }
        Map<UUID, BlocoPlano> blocos = blocoPlanoRepository
                .findAllById(emAndamento.stream().map(Execucao::getBlocoPlanoId).toList()).stream()
                .collect(Collectors.toMap(BlocoPlano::getId, Function.identity()));
        Map<UUID, Plano> planos = planoRepository
                .findAllById(blocos.values().stream().map(BlocoPlano::getPlanoId).distinct().toList()).stream()
                .filter(plano -> plano.getUsuarioId().equals(usuarioId))
                .collect(Collectors.toMap(Plano::getId, Function.identity()));

        for (Execucao execucao : emAndamento) {
            BlocoPlano bloco = blocos.get(execucao.getBlocoPlanoId());
            Plano plano = bloco == null ? null : planos.get(bloco.getPlanoId());
            if (plano != null && planoExecutavel(bloco, plano)) {
                return Optional.of(mapearItemUnico(usuarioId, bloco, execucao));
            }
        }
        return Optional.empty();
    }

    private ItemExecucaoResponse mapearItemUnico(UUID usuarioId, BlocoPlano bloco, Execucao execucao) {
        Map<UUID, Tarefa> tarefas = bloco.getTarefaId() == null
                ? Map.of()
                : tarefaRepository.findById(bloco.getTarefaId())
                        .map(t -> Map.of(t.getId(), t))
                        .orElse(Map.of());
        Map<UUID, Habito> habitos = bloco.getHabitoId() == null
                ? Map.of()
                : habitoRepository.findById(bloco.getHabitoId())
                        .map(h -> Map.of(h.getId(), h))
                        .orElse(Map.of());
        Map<UUID, String> nomesProjeto = tarefas.values().stream()
                .map(Tarefa::getProjetoId)
                .filter(Objects::nonNull)
                .findFirst()
                .flatMap(projetoRepository::findById)
                .map(p -> Map.of(p.getId(), p.getNome()))
                .orElse(Map.of());
        EsperasDeOrigem esperas = esperaService.enriquecerTarefas(usuarioId, tarefas.values());
        Map<UUID, EstadoPausa> pausas = estadosPausa(List.of(execucao));
        return mapearItem(bloco, tarefas, habitos, nomesProjeto, Map.of(bloco.getId(), execucao), esperas, pausas);
    }

    private ItemExecucaoResponse mapearItem(
            BlocoPlano bloco,
            Map<UUID, Tarefa> tarefas,
            Map<UUID, Habito> habitos,
            Map<UUID, String> nomesProjeto,
            Map<UUID, Execucao> execucoes,
            EsperasDeOrigem esperas,
            Map<UUID, EstadoPausa> pausas
    ) {
        Execucao execucao = execucoes.get(bloco.getId());
        EstadoPausa pausa = execucao == null
                ? EstadoPausa.nenhuma()
                : pausas.getOrDefault(execucao.getId(), EstadoPausa.nenhuma());
        if (bloco.getHabitoId() != null) {
            Habito habito = habitos.get(bloco.getHabitoId());
            if (habito == null) {
                throw new HabitoNaoEncontradoException();
            }
            return new ItemExecucaoResponse(
                    BlocoExecucaoResponse.from(bloco),
                    null,
                    HabitoResumoResponse.from(habito),
                    ExecucaoResponse.efetiva(execucao, pausa)
            );
        }
        Tarefa tarefa = tarefas.get(bloco.getTarefaId());
        if (tarefa == null) {
            throw new TarefaNaoEncontradaException();
        }
        String projetoNome = tarefa.getProjetoId() == null
                ? null
                : nomesProjeto.get(tarefa.getProjetoId());
        return new ItemExecucaoResponse(
                BlocoExecucaoResponse.from(bloco),
                TarefaResumoResponse.from(
                        tarefa,
                        projetoNome,
                        esperas.de(tarefa.getId()),
                        esperas.bloqueada(tarefa.getId())
                ),
                ExecucaoResponse.efetiva(execucao, pausa)
        );
    }

    /**
     * Concluir/abortar/iniciar só valem em plano avulso compatível com o bloco ou no plano
     * {@code APROVADO} que ainda é o corrente do dia (maior versão entre RASCUNHO/APROVADO).
     */
    boolean planoExecutavel(BlocoPlano bloco, Plano plano) {
        if (plano.getStatus() == StatusPlano.HABITO_AVULSO) {
            return bloco.getHabitoId() != null && bloco.getTarefaId() == null;
        }
        if (plano.getStatus() == StatusPlano.TAREFA_AVULSA) {
            return bloco.getTarefaId() != null && bloco.getHabitoId() == null;
        }
        if (plano.getStatus() != StatusPlano.APROVADO) {
            return false;
        }
        return planoRepository
                .findFirstByUsuarioIdAndDataAndStatusInOrderByVersaoDesc(
                        plano.getUsuarioId(), plano.getData(), STATUS_CORRENTE)
                .map(corrente -> corrente.getId().equals(plano.getId()))
                .orElse(false);
    }

    int somarMinutosEfetivosConcluidos(UUID tarefaId, UUID usuarioId) {
        List<Object[]> linhas = execucaoRepository.listarConcluidasComDuracaoBlocoPorTarefa(
                tarefaId,
                usuarioId,
                StatusExecucao.CONCLUIDO
        );
        List<UUID> ids = linhas.stream()
                .map(linha -> ((Execucao) linha[0]).getId())
                .filter(Objects::nonNull)
                .toList();
        Map<UUID, List<ExecucaoPausa>> pausasPorExecucao = ids.isEmpty()
                ? Map.of()
                : pausaRepository.findByExecucaoIdIn(ids).stream()
                        .collect(Collectors.groupingBy(ExecucaoPausa::getExecucaoId));
        int soma = 0;
        for (Object[] linha : linhas) {
            Execucao e = (Execucao) linha[0];
            int duracaoBloco = ((Number) linha[1]).intValue();
            Instant fim = e.getConcluidoEm() != null ? e.getConcluidoEm() : clock.instant();
            int segundosPausa = ExecucaoPausaCalculo.segundosTotais(
                    pausasPorExecucao.getOrDefault(e.getId(), List.of()),
                    e.getIniciadoEm(),
                    fim);
            soma += XpMotor.minutosEfetivos(
                    duracaoBloco, e.getIniciadoEm(), e.getConcluidoEm(), segundosPausa);
        }
        return soma;
    }

    EstadoPausa estadoPausa(Execucao execucao) {
        if (execucao == null || execucao.getId() == null) {
            return EstadoPausa.nenhuma();
        }
        return ExecucaoPausaCalculo.estado(
                execucao, pausaRepository.findByExecucaoIdOrderByIniciadoEmAsc(execucao.getId()));
    }

    int segundosPausaAposFechar(Execucao execucao, Instant fim) {
        return ExecucaoPausaCalculo.segundosTotais(
                pausaRepository.findByExecucaoIdOrderByIniciadoEmAsc(execucao.getId()),
                execucao.getIniciadoEm(),
                fim);
    }

    private Map<UUID, EstadoPausa> estadosPausa(java.util.Collection<Execucao> execucoes) {
        List<UUID> ids = execucoes.stream().map(Execucao::getId).filter(Objects::nonNull).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<ExecucaoPausa>> porExecucao = pausaRepository.findByExecucaoIdIn(ids).stream()
                .collect(Collectors.groupingBy(ExecucaoPausa::getExecucaoId));
        Map<UUID, EstadoPausa> estados = new java.util.HashMap<>();
        for (Execucao execucao : execucoes) {
            estados.put(
                    execucao.getId(),
                    ExecucaoPausaCalculo.estado(
                            execucao, porExecucao.getOrDefault(execucao.getId(), List.of())));
        }
        return estados;
    }
}
