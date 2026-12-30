package com.controlerotina.marco.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.marco.entity.TipoMarco;
import com.controlerotina.marco.repository.MarcoRepository;
import com.controlerotina.objetivo.dto.ObjetivoEvolucaoResponse;
import com.controlerotina.objetivo.dto.ObjetivoProgressoResponse;
import com.controlerotina.objetivo.dto.PontoEvolucaoResponse;
import com.controlerotina.objetivo.entity.Objetivo;
import com.controlerotina.objetivo.repository.ObjetivoRepository;
import com.controlerotina.objetivo.service.ObjetivoConjunto;
import com.controlerotina.objetivo.service.ObjetivoEvolucaoService;
import com.controlerotina.objetivo.service.ObjetivoProgressoService;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;

/** Concede os marcos que faltam, avaliando todo o histórico do usuário. Nunca altera nem retira os existentes. */
@Service
public class MarcoConcessaoService {

    private static final List<Integer> LIMITES_SEMANAS = List.of(1, 4, 12, 26, 52);
    private static final List<Integer> LIMITES_HORAS = List.of(10, 50, 100, 250);

    private final MarcoRepository marcoRepository;
    private final MarcoConsultaService consulta;
    private final ObjetivoRepository objetivoRepository;
    private final ObjetivoVinculoService vinculos;
    private final ObjetivoProgressoService progresso;
    private final ObjetivoEvolucaoService evolucao;
    private final Clock clock;

    public MarcoConcessaoService(
            MarcoRepository marcoRepository,
            MarcoConsultaService consulta,
            ObjetivoRepository objetivoRepository,
            ObjetivoVinculoService vinculos,
            ObjetivoProgressoService progresso,
            ObjetivoEvolucaoService evolucao,
            Clock clock
    ) {
        this.marcoRepository = marcoRepository;
        this.consulta = consulta;
        this.objetivoRepository = objetivoRepository;
        this.vinculos = vinculos;
        this.progresso = progresso;
        this.evolucao = evolucao;
        this.clock = clock;
    }

    @Transactional
    public void verificar(UUID usuarioId) {
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        Set<Chave> concedidos = marcoRepository.findByUsuarioId(usuarioId).stream()
                .map(marco -> new Chave(marco.getObjetivoId(), marco.getLimite()))
                .collect(Collectors.toSet());
        verificarSemanas(usuarioId, hoje, concedidos);
        verificarHoras(usuarioId, hoje, concedidos);
    }

    private void verificarSemanas(UUID usuarioId, LocalDate hoje, Set<Chave> concedidos) {
        List<LocalDate> semanas = consulta.semanasCumpridas(usuarioId, hoje);
        for (int limite : LIMITES_SEMANAS) {
            if (semanas.size() >= limite && !concedidos.contains(new Chave(null, limite))) {
                LocalDate domingo = semanas.get(limite - 1).plusDays(6);
                conceder(usuarioId, TipoMarco.SEMANAS_CUMPRIDAS, null, limite, domingo);
            }
        }
    }

    private void verificarHoras(UUID usuarioId, LocalDate hoje, Set<Chave> concedidos) {
        // Ordem fixa: verificações concorrentes inserem na mesma sequência e não entram em deadlock.
        List<Objetivo> objetivos = objetivoRepository.findByUsuarioIdOrderById(usuarioId);
        Map<UUID, ObjetivoConjunto> conjuntos = vinculos.resolverConjuntos(
                objetivos.stream().map(Objetivo::getId).toList());
        Map<UUID, ObjetivoProgressoResponse> progressos = progresso.calcularLote(objetivos, conjuntos);

        for (Objetivo objetivo : objetivos) {
            UUID objetivoId = objetivo.getId();
            ObjetivoProgressoResponse feito = progressos.get(objetivoId);
            if (feito == null) {
                continue;
            }
            List<Integer> novos = LIMITES_HORAS.stream()
                    .filter(limite -> feito.minutosConcluidos() >= limite * 60)
                    .filter(limite -> !concedidos.contains(new Chave(objetivoId, limite)))
                    .toList();
            if (novos.isEmpty()) {
                continue;
            }
            ObjetivoEvolucaoResponse curva = evolucao.calcular(objetivo, conjuntos.get(objetivoId));
            for (int limite : novos) {
                conceder(usuarioId, TipoMarco.HORAS_OBJETIVO, objetivoId, limite,
                        diaAlcancado(curva, limite * 60, hoje));
            }
        }
    }

    /** Dia em que o acumulado chegou a {@code minutos}; {@code hoje} se isso ocorreu só com minutos sem data. */
    private static LocalDate diaAlcancado(ObjetivoEvolucaoResponse curva, int minutos, LocalDate hoje) {
        if (curva.antesDoHistorico() >= minutos) {
            return hoje;
        }
        return curva.pontos().stream()
                .filter(ponto -> ponto.minutosAcumulados() >= minutos)
                .map(PontoEvolucaoResponse::data)
                .findFirst()
                .orElse(hoje);
    }

    private void conceder(UUID usuarioId, TipoMarco tipo, @Nullable UUID objetivoId, int limite, LocalDate dia) {
        marcoRepository.concederSeNovo(
                UUID.randomUUID(), usuarioId, tipo.name(), objetivoId, limite, dia, clock.instant());
    }

    /** Objetivo nulo identifica os marcos de semanas. */
    private record Chave(@Nullable UUID objetivoId, int limite) {
    }
}
