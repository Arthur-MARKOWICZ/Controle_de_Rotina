package com.controlerotina.habito.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.CumprimentoHabitoLinha;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.execucao.service.ExecucaoPausaLeitura;
import com.controlerotina.habito.dto.ClassificacaoHabito;
import com.controlerotina.habito.dto.HabitoHistoricoDiaResponse;
import com.controlerotina.habito.dto.HabitoPanoramaResponse;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.HabitoMetricaDia;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoMetricaDiaRepository;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.historico.PeriodoBRT;

/**
 * Panorama de aderência dos hábitos ativos, calculado na leitura (janela fixa de 28 dias, BRT).
 * "Cumprido" = dia com a meta atingida (tempo suficiente ou valor &gt;= meta da métrica).
 * O dia de hoje só entra nos dias previstos se já foi cumprido, para não punir o que ainda dá tempo de fazer.
 */
@Service
public class HabitoPanoramaService {

    static final int JANELA_DIAS = 14;
    static final int DIAS_PARADO = 7;
    static final int ADERENCIA_MINIMA = 50;
    static final int QUEDA_ATENCAO = 15;

    private final HabitoRepository habitoRepository;
    private final ExecucaoRepository execucaoRepository;
    private final HabitoMetricaDiaRepository metricaDiaRepository;
    private final ExecucaoPausaLeitura pausaLeitura;
    private final Clock clock;

    public HabitoPanoramaService(
            HabitoRepository habitoRepository,
            ExecucaoRepository execucaoRepository,
            HabitoMetricaDiaRepository metricaDiaRepository,
            ExecucaoPausaLeitura pausaLeitura,
            Clock clock
    ) {
        this.habitoRepository = habitoRepository;
        this.execucaoRepository = execucaoRepository;
        this.metricaDiaRepository = metricaDiaRepository;
        this.pausaLeitura = pausaLeitura;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<HabitoPanoramaResponse> listar(UUID usuarioId) {
        List<Habito> habitos = habitoRepository.findByUsuarioIdAndStatusAndDeletedAtIsNull(
                usuarioId, StatusHabito.ATIVO);
        if (habitos.isEmpty()) {
            return List.of();
        }
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        LocalDate inicio = hoje.minusDays(2L * JANELA_DIAS - 1);
        Map<UUID, Set<LocalDate>> cumpridos = carregarCumpridos(usuarioId, habitos, inicio, hoje);

        return habitos.stream()
                .map(h -> calcular(h, cumpridos.getOrDefault(h.getId(), Set.of()), hoje))
                .sorted(Comparator.comparing(HabitoPanoramaResponse::classificacao)
                        .thenComparing(r -> r.aderencia14d() == null ? 101 : r.aderencia14d()))
                .toList();
    }

    private Map<UUID, Set<LocalDate>> carregarCumpridos(
            UUID usuarioId, List<Habito> habitos, LocalDate inicio, LocalDate hoje) {
        List<UUID> idsTempo = habitos.stream().filter(h -> !h.isMetrica()).map(Habito::getId).toList();
        List<UUID> idsMetrica = habitos.stream().filter(Habito::isMetrica).map(Habito::getId).toList();
        Map<UUID, Set<LocalDate>> resultado = new HashMap<>();

        if (!idsTempo.isEmpty()) {
            Map<UUID, List<CumprimentoHabitoLinha>> porHabito = pausaLeitura.aplicar(execucaoRepository
                    .listarCumprimentosHabitosNoIntervalo(
                            usuarioId, idsTempo, inicio, hoje, StatusExecucao.CONCLUIDO))
                    .stream().collect(Collectors.groupingBy(CumprimentoHabitoLinha::habitoId));
            porHabito.forEach((id, linhas) -> resultado.put(id, HabitoHistoricoService.agrupar(linhas).stream()
                    .filter(HabitoHistoricoDiaResponse::suficiente)
                    .map(HabitoHistoricoDiaResponse::data)
                    .collect(Collectors.toSet())));
        }
        if (!idsMetrica.isEmpty()) {
            for (HabitoMetricaDia dia : metricaDiaRepository.findByHabitoIdInAndDataBetween(idsMetrica, inicio, hoje)) {
                if (dia.getValor() > 0 && dia.getValor() >= dia.getMetaDia()) {
                    resultado.computeIfAbsent(dia.getHabitoId(), k -> new HashSet<>()).add(dia.getData());
                }
            }
        }
        return resultado;
    }

    HabitoPanoramaResponse calcular(Habito habito, Set<LocalDate> cumpridos, LocalDate hoje) {
        LocalDate criado = habito.getCreatedAt().atZone(PeriodoBRT.ZONE).toLocalDate();
        Set<DiaSemana> dias = habito.getDiasSemana();

        Integer atual = aderencia(dias, cumpridos, criado, hoje.minusDays(JANELA_DIAS - 1L), hoje, hoje);
        Integer anterior = aderencia(dias, cumpridos, criado,
                hoje.minusDays(2L * JANELA_DIAS - 1), hoje.minusDays(JANELA_DIAS), hoje);

        LocalDate ultimo = cumpridos.stream().max(LocalDate::compareTo).orElse(null);
        LocalDate referencia = ultimo != null ? ultimo : max(criado, hoje.minusDays(2L * JANELA_DIAS - 1));
        int semCumprir = (int) (hoje.toEpochDay() - referencia.toEpochDay());

        return new HabitoPanoramaResponse(habito.getId(), habito.getTitulo(), habito.getTipo(),
                atual, anterior, habito.getStreakAtual(), habito.getMelhorStreak(), semCumprir,
                classificar(semCumprir, hoje.toEpochDay() - criado.toEpochDay(), atual, anterior));
    }

    static ClassificacaoHabito classificar(
            int diasSemCumprir, long diasDeVida, @Nullable Integer atual, @Nullable Integer anterior) {
        if (diasSemCumprir >= DIAS_PARADO && diasDeVida >= DIAS_PARADO) {
            return ClassificacaoHabito.PARADO;
        }
        // Hábito com menos de 7 dias de vida ainda não tem histórico para ser julgado.
        if (diasDeVida >= DIAS_PARADO && atual != null && (atual < ADERENCIA_MINIMA
                || (anterior != null && anterior - atual >= QUEDA_ATENCAO))) {
            return ClassificacaoHabito.ATENCAO;
        }
        return ClassificacaoHabito.EM_DIA;
    }

    private static @Nullable Integer aderencia(
            Set<DiaSemana> diasSemana, Set<LocalDate> cumpridos,
            LocalDate criado, LocalDate de, LocalDate ate, LocalDate hoje) {
        int previstos = 0;
        int ok = 0;
        for (LocalDate d = max(de, criado); !d.isAfter(ate); d = d.plusDays(1)) {
            if (!diasSemana.contains(DiaSemana.de(d))) {
                continue;
            }
            boolean cumprido = cumpridos.contains(d);
            if (d.equals(hoje) && !cumprido) {
                continue;
            }
            previstos++;
            if (cumprido) {
                ok++;
            }
        }
        return previstos == 0 ? null : ok * 100 / previstos;
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }
}
