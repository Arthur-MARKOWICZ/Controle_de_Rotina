package com.controlerotina.habito.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.repository.HabitoMetricaDiaRepository;
import com.controlerotina.historico.PeriodoBRT;

@Service
public class HabitoStreakService {

    private final ExecucaoRepository execucaoRepository;
    private final HabitoMetricaDiaRepository metricaDiaRepository;
    private final Clock clock;

    public HabitoStreakService(
            ExecucaoRepository execucaoRepository,
            HabitoMetricaDiaRepository metricaDiaRepository,
            Clock clock
    ) {
        this.execucaoRepository = execucaoRepository;
        this.metricaDiaRepository = metricaDiaRepository;
        this.clock = clock;
    }

    /**
     * Recalcula a sequência de um hábito {@code METRICA} após mudar o valor de {@code dia}: conta os
     * dias agendados consecutivos com valor &gt; 0 terminando em {@code dia} (ou no dia agendado
     * anterior, se {@code dia} ficou sem progresso). O recorde nunca desce.
     * O chamador já gravou o valor do dia (flush) antes de chamar.
     */
    @Transactional
    public void recalcularMetrica(Habito habito, LocalDate dia) {
        Set<LocalDate> comProgresso = new HashSet<>(
                metricaDiaRepository.listarDatasComProgressoAte(habito.getId(), dia));
        int streak = comProgresso.contains(dia) ? 1 : 0;
        LocalDate cursor = ultimoDiaAgendadoAntes(dia, habito.getDiasSemana());
        while (cursor != null && comProgresso.contains(cursor)) {
            streak++;
            cursor = ultimoDiaAgendadoAntes(cursor, habito.getDiasSemana());
        }
        habito.atualizarStreak(streak, Math.max(habito.getMelhorStreak(), streak), clock.instant());
    }

    /**
     * @param jaCumpridoAntes true se já existia execução CONCLUIDO do hábito em {@code dataPlano}
     *                        antes desta conclusão (idempotência).
     */
    @Transactional
    public void registrarCumprimento(Habito habito, LocalDate dataPlano, boolean jaCumpridoAntes) {
        if (jaCumpridoAntes) {
            return;
        }

        LocalDate anterior = ultimoDiaAgendadoAntes(dataPlano, habito.getDiasSemana());
        int streakAtual;
        if (anterior != null && execucaoRepository.existsCumprimentoHabitoNaData(
                habito.getId(), anterior, StatusExecucao.CONCLUIDO)) {
            streakAtual = habito.getStreakAtual() + 1;
        } else {
            streakAtual = 1;
        }
        int melhor = Math.max(habito.getMelhorStreak(), streakAtual);
        habito.atualizarStreak(streakAtual, melhor, clock.instant());
    }

    /**
     * @return true se o streak foi alterado (precisa persistir).
     */
    @Transactional
    public boolean aplicarQuebraPreguicosa(Habito habito) {
        if (habito.getStreakAtual() <= 0) {
            return false;
        }
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        if (hojeEstaCumprido(habito, hoje)) {
            return false;
        }
        LocalDate anterior = ultimoDiaAgendadoAntes(hoje, habito.getDiasSemana());
        if (anterior == null) {
            return false;
        }
        if (!cumprido(habito, anterior)) {
            habito.atualizarStreak(0, habito.getMelhorStreak(), clock.instant());
            return true;
        }
        return false;
    }

    /**
     * Aplica quebra preguiçosa em lote com uma query de cumprimentos nas datas relevantes.
     *
     * @return hábitos cujo streak mudou (para persistência explícita).
     */
    @Transactional
    public List<Habito> aplicarQuebraPreguicosaEmLote(Collection<Habito> habitos) {
        if (habitos == null || habitos.isEmpty()) {
            return List.of();
        }
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        Set<UUID> idsTempo = new HashSet<>();
        Set<UUID> idsMetrica = new HashSet<>();
        Set<LocalDate> datas = new HashSet<>();
        datas.add(hoje);

        Map<UUID, LocalDate> anteriorPorHabito = new HashMap<>();
        for (Habito habito : habitos) {
            if (habito.getStreakAtual() <= 0) {
                continue;
            }
            (habito.isMetrica() ? idsMetrica : idsTempo).add(habito.getId());
            LocalDate anterior = ultimoDiaAgendadoAntes(hoje, habito.getDiasSemana());
            if (anterior != null) {
                anteriorPorHabito.put(habito.getId(), anterior);
                datas.add(anterior);
            }
        }
        if (idsTempo.isEmpty() && idsMetrica.isEmpty()) {
            return List.of();
        }

        Set<String> cumpridos = carregarCumprimentos(idsTempo, idsMetrica, datas);
        List<Habito> alterados = new java.util.ArrayList<>();
        for (Habito habito : habitos) {
            if (habito.getStreakAtual() <= 0) {
                continue;
            }
            if (habito.getDiasSemana().contains(DiaSemana.de(hoje))
                    && cumpridos.contains(chave(habito.getId(), hoje))) {
                continue;
            }
            LocalDate anterior = anteriorPorHabito.get(habito.getId());
            if (anterior == null) {
                continue;
            }
            if (!cumpridos.contains(chave(habito.getId(), anterior))) {
                habito.atualizarStreak(0, habito.getMelhorStreak(), clock.instant());
                alterados.add(habito);
            }
        }
        return List.copyOf(alterados);
    }

    private boolean hojeEstaCumprido(Habito habito, LocalDate hoje) {
        return habito.getDiasSemana().contains(DiaSemana.de(hoje)) && cumprido(habito, hoje);
    }

    private boolean cumprido(Habito habito, LocalDate data) {
        if (habito.isMetrica()) {
            return metricaDiaRepository.existsByHabitoIdAndDataAndValorGreaterThan(habito.getId(), data, 0);
        }
        return execucaoRepository.existsCumprimentoHabitoNaData(
                habito.getId(), data, StatusExecucao.CONCLUIDO);
    }

    private Set<String> carregarCumprimentos(Set<UUID> idsTempo, Set<UUID> idsMetrica, Set<LocalDate> datas) {
        Set<String> cumpridos = new HashSet<>();
        if (!idsTempo.isEmpty()) {
            for (Object[] row : execucaoRepository.listarCumprimentosHabitoNasDatas(
                    idsTempo, datas, StatusExecucao.CONCLUIDO)) {
                cumpridos.add(chave((UUID) row[0], (LocalDate) row[1]));
            }
        }
        if (!idsMetrica.isEmpty()) {
            for (Object[] row : metricaDiaRepository.listarCumprimentosNasDatas(idsMetrica, datas)) {
                cumpridos.add(chave((UUID) row[0], (LocalDate) row[1]));
            }
        }
        return cumpridos;
    }

    private static String chave(UUID habitoId, LocalDate data) {
        return habitoId + "|" + data;
    }

    static LocalDate ultimoDiaAgendadoAntes(LocalDate data, Set<DiaSemana> diasSemana) {
        if (diasSemana == null || diasSemana.isEmpty()) {
            return null;
        }
        LocalDate cursor = data.minusDays(1);
        for (int i = 0; i < 14; i++) {
            if (diasSemana.contains(DiaSemana.de(cursor))) {
                return cursor;
            }
            cursor = cursor.minusDays(1);
        }
        return null;
    }
}
