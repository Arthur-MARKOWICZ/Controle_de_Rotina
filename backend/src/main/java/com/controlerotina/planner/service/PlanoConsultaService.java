package com.controlerotina.planner.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.capacidade.repository.JanelaHorarioRepository;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.planner.dto.BlocoPlanoResponse;
import com.controlerotina.planner.dto.ItemNaoAlocadoResponse;
import com.controlerotina.planner.dto.PlanoResponse;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.motor.PosicionadorJanelas;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.PlanoNaoEncontradoException;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@Service
public class PlanoConsultaService {

    private static final List<StatusPlano> STATUS_CORRENTE = List.of(
            StatusPlano.RASCUNHO,
            StatusPlano.APROVADO
    );

    private final PlanoRepository planoRepository;
    private final BlocoPlanoRepository blocoPlanoRepository;
    private final TarefaRepository tarefaRepository;
    private final HabitoRepository habitoRepository;
    private final ProjetoRepository projetoRepository;
    private final JanelaHorarioRepository janelaHorarioRepository;
    private final ExecucaoRepository execucaoRepository;

    public PlanoConsultaService(
            PlanoRepository planoRepository,
            BlocoPlanoRepository blocoPlanoRepository,
            TarefaRepository tarefaRepository,
            HabitoRepository habitoRepository,
            ProjetoRepository projetoRepository,
            JanelaHorarioRepository janelaHorarioRepository,
            ExecucaoRepository execucaoRepository
    ) {
        this.planoRepository = planoRepository;
        this.blocoPlanoRepository = blocoPlanoRepository;
        this.tarefaRepository = tarefaRepository;
        this.habitoRepository = habitoRepository;
        this.projetoRepository = projetoRepository;
        this.janelaHorarioRepository = janelaHorarioRepository;
        this.execucaoRepository = execucaoRepository;
    }

    @Transactional(readOnly = true)
    public Optional<PlanoResponse> buscarPorData(UUID usuarioId, LocalDate data, Integer versao) {
        Optional<Plano> plano = versao == null
                ? planoRepository.findFirstByUsuarioIdAndDataAndStatusInOrderByVersaoDesc(
                        usuarioId, data, STATUS_CORRENTE)
                : planoRepository.findByUsuarioIdAndDataAndVersao(usuarioId, data, versao)
                        .filter(p -> p.getStatus() != StatusPlano.DESCARTADO);

        return plano.map(this::montarResposta);
    }

    @Transactional(readOnly = true)
    public Optional<PlanoResponse> buscarPorId(UUID usuarioId, UUID id) {
        return planoRepository.findByIdAndUsuarioId(id, usuarioId)
                .filter(p -> p.getStatus() != StatusPlano.DESCARTADO)
                .map(this::montarResposta);
    }

    private PlanoResponse montarResposta(Plano plano) {
        List<BlocoPlano> blocos = blocoPlanoRepository.findByPlanoIdOrderByOrdemAsc(plano.getId());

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

        Map<UUID, String> nomesProjeto = nomesDosProjetos(tarefas.values());

        Set<UUID> divisiveis = blocosDivisiveis(plano, blocos);
        List<BlocoPlanoResponse> blocosResponse = blocos.stream()
                .map(bloco -> mapearBloco(bloco, tarefas, habitos, nomesProjeto, divisiveis))
                .toList();

        boolean propostaPendente = plano.getStatus() == StatusPlano.RASCUNHO
                && plano.getPropostaId() != null
                && planoRepository.existsByUsuarioIdAndDataAndStatus(
                        plano.getUsuarioId(), plano.getData(), StatusPlano.APROVADO);

        List<ItemNaoAlocadoResponse> omitidos = plano.getItensNaoAlocados().stream()
                .map(ItemNaoAlocadoResponse::from)
                .toList();

        return PlanoResponse.from(plano, blocosResponse, propostaPendente, omitidos);
    }

    private Set<UUID> blocosDivisiveis(Plano plano, List<BlocoPlano> blocos) {
        List<BlocoPlano> fora = blocos.stream()
                .filter(b -> b.isForaJanela() && b.getTarefaId() != null)
                .toList();
        if (fora.isEmpty() || plano.getStatus() != StatusPlano.RASCUNHO) {
            return Set.of();
        }
        var janelas = BlocosNasJanelas.janelasDoDia(
                janelaHorarioRepository.findByUsuarioId(plano.getUsuarioId()), plano.getData());
        var ocupados = BlocosNasJanelas.ocupados(blocos, BlocosNasJanelas.concluidos(
                planoRepository, blocoPlanoRepository, execucaoRepository, plano.getUsuarioId(), plano.getData()));
        return fora.stream()
                .filter(b -> !PosicionadorJanelas.dividir(janelas, ocupados, b.getDuracaoMinutos()).isEmpty())
                .map(BlocoPlano::getId)
                .collect(Collectors.toSet());
    }

    private BlocoPlanoResponse mapearBloco(
            BlocoPlano bloco,
            Map<UUID, Tarefa> tarefas,
            Map<UUID, Habito> habitos,
            Map<UUID, String> nomesProjeto,
            Set<UUID> divisiveis
    ) {
        if (bloco.getHabitoId() != null) {
            Habito habito = habitos.get(bloco.getHabitoId());
            if (habito == null) {
                throw new PlanoNaoEncontradoException();
            }
            return BlocoPlanoResponse.fromHabito(bloco, habito);
        }
        Tarefa tarefa = tarefas.get(bloco.getTarefaId());
        if (tarefa == null) {
            throw new PlanoNaoEncontradoException();
        }
        String projetoNome = tarefa.getProjetoId() == null
                ? null
                : nomesProjeto.get(tarefa.getProjetoId());
        return BlocoPlanoResponse.from(bloco, tarefa, projetoNome, divisiveis.contains(bloco.getId()));
    }

    private Map<UUID, String> nomesDosProjetos(Collection<Tarefa> tarefas) {
        Set<UUID> ids = tarefas.stream()
                .map(Tarefa::getProjetoId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        if (ids.isEmpty()) {
            return Map.of();
        }
        return projetoRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Projeto::getId, Projeto::getNome));
    }
}
