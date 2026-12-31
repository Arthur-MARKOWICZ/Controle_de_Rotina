package com.controlerotina.objetivo.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.habito.entity.HabitoMetricaDia;
import com.controlerotina.habito.repository.HabitoFonteLinha;
import com.controlerotina.habito.repository.HabitoMetricaDiaRepository;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.objetivo.dto.AlvoEvolucaoResponse;
import com.controlerotina.objetivo.dto.FonteAlvo;
import com.controlerotina.objetivo.dto.ObjetivoAlvoResponse;
import com.controlerotina.objetivo.dto.PontoAlvoResponse;
import com.controlerotina.objetivo.dto.RitmoResponse;
import com.controlerotina.objetivo.dto.SituacaoRitmo;
import com.controlerotina.objetivo.entity.Objetivo;
import com.controlerotina.objetivo.entity.ObjetivoHabito;
import com.controlerotina.objetivo.entity.ObjetivoLancamento;
import com.controlerotina.objetivo.repository.ObjetivoHabitoRepository;
import com.controlerotina.objetivo.repository.ObjetivoLancamentoRepository;
import com.controlerotina.objetivo.service.RegrasContagemObjetivo.Janela;

/**
 * Avanço, ritmo e evolução do alvo, em lote: no máximo quatro consultas, qualquer que seja o número de
 * metas. O recorte por período é feito em memória, e o avanço é a soma dos mesmos dias da evolução.
 */
@Service
public class ObjetivoAlvoService {

    private final ObjetivoLancamentoRepository lancamentoRepository;
    private final HabitoMetricaDiaRepository metricaDiaRepository;
    private final HabitoRepository habitoRepository;
    private final ObjetivoHabitoRepository objetivoHabitoRepository;
    private final Clock clock;

    public ObjetivoAlvoService(
            ObjetivoLancamentoRepository lancamentoRepository,
            HabitoMetricaDiaRepository metricaDiaRepository,
            HabitoRepository habitoRepository,
            ObjetivoHabitoRepository objetivoHabitoRepository,
            Clock clock
    ) {
        this.lancamentoRepository = lancamentoRepository;
        this.metricaDiaRepository = metricaDiaRepository;
        this.habitoRepository = habitoRepository;
        this.objetivoHabitoRepository = objetivoHabitoRepository;
        this.clock = clock;
    }

    /** Só as metas com alvo aparecem no resultado. */
    @Transactional(readOnly = true)
    public Map<UUID, ObjetivoAlvoResponse> calcularLote(Collection<Objetivo> objetivos) {
        List<Objetivo> comAlvo = objetivos.stream().filter(objetivo -> objetivo.getAlvoValor() != null).toList();
        if (comAlvo.isEmpty()) {
            return Map.of();
        }
        LocalDate hoje = hoje();
        Map<UUID, SortedMap<LocalDate, Long>> dias = avancoPorDia(comAlvo, hoje);
        Map<UUID, HabitoFonteLinha> fontes = fontes(comAlvo);

        Map<UUID, ObjetivoAlvoResponse> alvos = new HashMap<>();
        for (Objetivo objetivo : comAlvo) {
            long avanco = dias.getOrDefault(objetivo.getId(), new TreeMap<>()).values().stream()
                    .mapToLong(Long::longValue)
                    .sum();
            int valor = objetivo.getAlvoValor();
            int percentual = (int) Math.min(100, 100 * avanco / valor);
            HabitoFonteLinha fonte = fontes.get(objetivo.getAlvoHabitoId());
            alvos.put(objetivo.getId(), new ObjetivoAlvoResponse(
                    valor,
                    unidade(objetivo, fonte),
                    fonte == null ? FonteAlvo.MANUAL : FonteAlvo.HABITO,
                    objetivo.getAlvoHabitoId(),
                    fonte == null ? null : fonte.titulo(),
                    fonte != null && fonte.deletedAt() != null,
                    avanco,
                    percentual,
                    ritmo(objetivo, avanco, hoje)));
        }
        return alvos;
    }

    /** Nulo sem alvo. */
    @Transactional(readOnly = true)
    public @Nullable AlvoEvolucaoResponse evolucao(Objetivo objetivo) {
        if (objetivo.getAlvoValor() == null) {
            return null;
        }
        List<Objetivo> meta = List.of(objetivo);
        List<PontoAlvoResponse> pontos = new ArrayList<>();
        long acumulado = 0;
        for (var dia : avancoPorDia(meta, hoje()).getOrDefault(objetivo.getId(), new TreeMap<>()).entrySet()) {
            acumulado += dia.getValue();
            pontos.add(new PontoAlvoResponse(dia.getKey(), dia.getValue(), acumulado));
        }
        return new AlvoEvolucaoResponse(
                objetivo.getAlvoValor(),
                unidade(objetivo, fontes(meta).get(objetivo.getAlvoHabitoId())),
                pontos);
    }

    /** Valor de cada dia que conta no alvo, por meta. Dias zerados ficam de fora. */
    private Map<UUID, SortedMap<LocalDate, Long>> avancoPorDia(List<Objetivo> comAlvo, LocalDate hoje) {
        Map<UUID, SortedMap<LocalDate, Long>> porMeta = new HashMap<>();
        somarLancamentos(comAlvo.stream().filter(o -> o.getAlvoHabitoId() == null).toList(), hoje, porMeta);
        somarHabitos(comAlvo.stream().filter(o -> o.getAlvoHabitoId() != null).toList(), hoje, porMeta);
        return porMeta;
    }

    private void somarLancamentos(
            List<Objetivo> manuais,
            LocalDate hoje,
            Map<UUID, SortedMap<LocalDate, Long>> porMeta
    ) {
        if (manuais.isEmpty()) {
            return;
        }
        Map<UUID, List<ObjetivoLancamento>> lancamentos = lancamentoRepository
                .findByObjetivoIdIn(manuais.stream().map(Objetivo::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(ObjetivoLancamento::getObjetivoId));
        for (Objetivo objetivo : manuais) {
            Janela periodo = RegrasContagemObjetivo.periodoAlvo(objetivo, null, hoje);
            for (ObjetivoLancamento lancamento : lancamentos.getOrDefault(objetivo.getId(), List.of())) {
                if (periodo.contem(lancamento.getData())) {
                    somar(porMeta, objetivo, lancamento.getData(), lancamento.getValor());
                }
            }
        }
    }

    private void somarHabitos(
            List<Objetivo> doHabito,
            LocalDate hoje,
            Map<UUID, SortedMap<LocalDate, Long>> porMeta
    ) {
        if (doHabito.isEmpty()) {
            return;
        }
        Map<UUID, List<ObjetivoHabito>> vinculos = objetivoHabitoRepository
                .findByObjetivoIdIn(doHabito.stream().map(Objetivo::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(ObjetivoHabito::getObjetivoId));
        Map<Objetivo, Janela> periodos = new HashMap<>();
        for (Objetivo objetivo : doHabito) {
            Instant vinculadoEm = vinculos.getOrDefault(objetivo.getId(), List.of()).stream()
                    .filter(v -> v.getHabitoId().equals(objetivo.getAlvoHabitoId()))
                    .map(ObjetivoHabito::getCreatedAt)
                    .findFirst()
                    .orElse(null);
            // Sem início e sem vínculo não há de onde contar.
            if (objetivo.getInicio() == null && vinculadoEm == null) {
                continue;
            }
            Janela periodo = RegrasContagemObjetivo.periodoAlvo(objetivo, vinculadoEm, hoje);
            if (!periodo.vazia()) {
                periodos.put(objetivo, periodo);
            }
        }
        if (periodos.isEmpty()) {
            return;
        }
        LocalDate de = periodos.values().stream().map(Janela::inicio).min(Comparator.naturalOrder()).orElseThrow();
        LocalDate ate = periodos.values().stream().map(Janela::fim).max(Comparator.naturalOrder()).orElseThrow();
        Map<UUID, List<HabitoMetricaDia>> dias = metricaDiaRepository
                .findByHabitoIdInAndDataBetween(
                        periodos.keySet().stream().map(Objetivo::getAlvoHabitoId).distinct().toList(), de, ate)
                .stream()
                .collect(Collectors.groupingBy(HabitoMetricaDia::getHabitoId));
        periodos.forEach((objetivo, periodo) -> {
            for (HabitoMetricaDia dia : dias.getOrDefault(objetivo.getAlvoHabitoId(), List.of())) {
                if (dia.getValor() > 0 && periodo.contem(dia.getData())) {
                    somar(porMeta, objetivo, dia.getData(), dia.getValor());
                }
            }
        });
    }

    private static void somar(
            Map<UUID, SortedMap<LocalDate, Long>> porMeta,
            Objetivo objetivo,
            LocalDate data,
            long valor
    ) {
        porMeta.computeIfAbsent(objetivo.getId(), id -> new TreeMap<>()).merge(data, valor, Long::sum);
    }

    private Map<UUID, HabitoFonteLinha> fontes(List<Objetivo> comAlvo) {
        List<UUID> ids = comAlvo.stream()
                .map(Objetivo::getAlvoHabitoId)
                .filter(id -> id != null)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return new HashMap<>();
        }
        return habitoRepository.listarFontes(ids).stream()
                .collect(Collectors.toMap(HabitoFonteLinha::id, Function.identity()));
    }

    /** A unidade do hábito não é copiada: renomeá-la no hábito vale na meta. */
    private static String unidade(Objetivo objetivo, @Nullable HabitoFonteLinha fonte) {
        return fonte == null ? objetivo.getAlvoUnidade() : fonte.unidade();
    }

    /** Dias decorridos sobre dias do período, contando o primeiro e o último; o esperado é o piso. */
    private static @Nullable RitmoResponse ritmo(Objetivo objetivo, long avanco, LocalDate hoje) {
        LocalDate inicio = objetivo.getInicio();
        LocalDate prazo = objetivo.getPrazo();
        if (inicio == null || prazo == null || RegrasContagemObjetivo.naoIniciado(objetivo, hoje)) {
            return null;
        }
        LocalDate ate = RegrasContagemObjetivo.periodoAlvo(objetivo, null, hoje).fim();
        // Encerrada antes do início: nada decorreu.
        long decorridos = Math.max(0, ChronoUnit.DAYS.between(inicio, ate) + 1);
        long periodo = ChronoUnit.DAYS.between(inicio, prazo) + 1;
        int esperado = (int) (objetivo.getAlvoValor() * decorridos / periodo);
        return new RitmoResponse(esperado, avanco >= esperado ? SituacaoRitmo.NO_RITMO : SituacaoRitmo.ATRASADA);
    }

    private LocalDate hoje() {
        return LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
    }
}
