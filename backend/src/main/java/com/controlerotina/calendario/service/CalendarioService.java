package com.controlerotina.calendario.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.calendario.CalendarioAgregador;
import com.controlerotina.calendario.dto.CalendarioDiaResponse;
import com.controlerotina.calendario.dto.CalendarioResponse;
import com.controlerotina.calendario.dto.PeriodoCalendarioResponse;
import com.controlerotina.capacidade.dto.CapacidadeResolvidaResponse;
import com.controlerotina.capacidade.entity.OrigemCapacidade;
import com.controlerotina.capacidade.service.CapacidadeResolvidaService;
import com.controlerotina.habito.dto.HabitoDoDiaResponse;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.habito.service.HabitoDoDiaService;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@Service
public class CalendarioService {

    private final CapacidadeResolvidaService capacidadeResolvidaService;
    private final PlanoRepository planoRepository;
    private final BlocoPlanoRepository blocoPlanoRepository;
    private final TarefaRepository tarefaRepository;
    private final HabitoDoDiaService habitoDoDiaService;
    private final HabitoRepository habitoRepository;

    public CalendarioService(
            CapacidadeResolvidaService capacidadeResolvidaService,
            PlanoRepository planoRepository,
            BlocoPlanoRepository blocoPlanoRepository,
            TarefaRepository tarefaRepository,
            HabitoDoDiaService habitoDoDiaService,
            HabitoRepository habitoRepository
    ) {
        this.capacidadeResolvidaService = capacidadeResolvidaService;
        this.planoRepository = planoRepository;
        this.blocoPlanoRepository = blocoPlanoRepository;
        this.tarefaRepository = tarefaRepository;
        this.habitoDoDiaService = habitoDoDiaService;
        this.habitoRepository = habitoRepository;
    }

    @Transactional(readOnly = true)
    public CalendarioResponse consultar(UUID usuarioId, LocalDate dataDe, LocalDate dataAte) {
        CalendarioAgregador.validarIntervalo(dataDe, dataAte);

        Map<LocalDate, CapacidadeResolvidaResponse> capacidades = capacidadeResolvidaService
                .resolver(usuarioId, dataDe, dataAte)
                .stream()
                .collect(Collectors.toMap(CapacidadeResolvidaResponse::data, Function.identity()));

        List<Plano> planosAprovados = planoRepository
                .findByUsuarioIdAndStatusAndDataBetweenOrderByDataAscVersaoDesc(
                        usuarioId, StatusPlano.APROVADO, dataDe, dataAte);

        Map<LocalDate, Plano> planoPorDia = new HashMap<>();
        for (Plano plano : planosAprovados) {
            planoPorDia.putIfAbsent(plano.getData(), plano);
        }

        Map<UUID, List<BlocoPlano>> blocosPorPlano = carregarBlocos(planoPorDia.values().stream()
                .map(Plano::getId)
                .toList());

        Map<UUID, Tarefa> tarefasDeBlocos = carregarTarefas(
                blocosPorPlano.values().stream()
                        .flatMap(List::stream)
                        .map(BlocoPlano::getTarefaId)
                        .distinct()
                        .toList()
        );

        Map<UUID, String> titulosDeHabitos = carregarTitulosDeHabitos(blocosPorPlano);

        var inicioPeriodo = dataDe.atStartOfDay(PeriodoBRT.ZONE).toInstant();
        var fimPeriodoExclusivo = dataAte.plusDays(1).atStartOfDay(PeriodoBRT.ZONE).toInstant();
        List<Tarefa> tarefasComPrazo = tarefaRepository.findAtivasComPrazoNoPeriodo(
                usuarioId,
                StatusTarefa.FINALIZADA,
                inicioPeriodo,
                fimPeriodoExclusivo
        );

        List<CalendarioAgregador.TarefaPrazoInput> todasTarefas = tarefasComPrazo.stream()
                .map(t -> new CalendarioAgregador.TarefaPrazoInput(
                        t.getId(),
                        t.getTitulo(),
                        t.getPrazo(),
                        t.getStatus(),
                        t.getPrioridade(),
                        t.getDuracaoMinutos(),
                        t.getDeletedAt()
                ))
                .toList();

        Map<LocalDate, List<HabitoDoDiaResponse>> habitosPorDia =
                habitoDoDiaService.listarNoIntervalo(usuarioId, dataDe, dataAte);

        List<CalendarioDiaResponse> dias = new ArrayList<>();
        for (LocalDate data = dataDe; !data.isAfter(dataAte); data = data.plusDays(1)) {
            CapacidadeResolvidaResponse capacidade = capacidades.get(data);
            int capacidadeMinutos = capacidade == null ? 0 : capacidade.minutosDisponiveis();
            OrigemCapacidade origem = capacidade == null ? OrigemCapacidade.VAZIO : capacidade.origem();

            Plano plano = planoPorDia.get(data);
            List<CalendarioAgregador.PlanoCandidato> candidatos = List.of();
            if (plano != null) {
                List<BlocoPlano> blocos = blocosPorPlano.getOrDefault(plano.getId(), List.of());
                List<CalendarioAgregador.BlocoInput> blocosInput = blocos.stream()
                        .map(bloco -> {
                            Tarefa tarefa = bloco.getTarefaId() == null
                                    ? null
                                    : tarefasDeBlocos.get(bloco.getTarefaId());
                            String titulo = tarefa != null
                                    ? tarefa.getTitulo()
                                    : bloco.getHabitoId() == null ? "" : titulosDeHabitos.getOrDefault(bloco.getHabitoId(), "");
                            var prioridade = tarefa != null ? tarefa.getPrioridade() : null;
                            return new CalendarioAgregador.BlocoInput(
                                    bloco.getId(),
                                    bloco.getTarefaId(),
                                    bloco.getHabitoId(),
                                    titulo,
                                    bloco.getDuracaoMinutos(),
                                    bloco.getOrdem(),
                                    prioridade,
                                    bloco.getHoraInicio(),
                                    bloco.isForaJanela()
                            );
                        })
                        .toList();
                candidatos = List.of(new CalendarioAgregador.PlanoCandidato(
                        plano.getId(),
                        plano.getStatus(),
                        plano.getVersao(),
                        plano.isTemConflito(),
                        blocosInput
                ));
            }

            CalendarioAgregador.DiaMontado montado = CalendarioAgregador.montarDia(
                    data,
                    capacidadeMinutos,
                    origem,
                    candidatos,
                    todasTarefas
            );
            dias.add(CalendarioDiaResponse.from(
                    montado,
                    capacidade == null ? 0 : capacidade.minutosOcupados(),
                    capacidade == null ? 0 : capacidade.minutosForaDasJanelas(),
                    habitosPorDia.getOrDefault(data, List.of())
            ));
        }

        return new CalendarioResponse(new PeriodoCalendarioResponse(dataDe, dataAte), dias);
    }

    private Map<UUID, List<BlocoPlano>> carregarBlocos(List<UUID> planoIds) {
        if (planoIds.isEmpty()) {
            return Map.of();
        }
        return blocoPlanoRepository.findByPlanoIdInOrderByOrdemAsc(planoIds).stream()
                .collect(Collectors.groupingBy(BlocoPlano::getPlanoId));
    }

    private Map<UUID, String> carregarTitulosDeHabitos(Map<UUID, List<BlocoPlano>> blocosPorPlano) {
        List<UUID> ids = blocosPorPlano.values().stream()
                .flatMap(List::stream)
                .map(BlocoPlano::getHabitoId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return habitoRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Habito::getId, Habito::getTitulo));
    }

    private Map<UUID, Tarefa> carregarTarefas(List<UUID> tarefaIds) {
        List<UUID> ids = tarefaIds.stream().filter(id -> id != null).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return tarefaRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Tarefa::getId, Function.identity()));
    }
}
