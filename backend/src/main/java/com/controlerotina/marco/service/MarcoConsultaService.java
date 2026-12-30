package com.controlerotina.marco.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.marco.SemanasCumpridas;
import com.controlerotina.marco.dto.MarcoResponse;
import com.controlerotina.marco.dto.SemanasCumpridasResponse;
import com.controlerotina.marco.dto.SemanasCumpridasResponse.SemanaCumprida;
import com.controlerotina.marco.repository.MarcoRepository;

@Service
public class MarcoConsultaService {

    private static final int SEMANAS_NA_FAIXA = 26;

    private final MarcoRepository marcoRepository;
    private final Clock clock;

    public MarcoConsultaService(MarcoRepository marcoRepository, Clock clock) {
        this.marcoRepository = marcoRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<MarcoResponse> listar(UUID usuarioId) {
        return marcoRepository.listar(usuarioId);
    }

    @Transactional(readOnly = true)
    public SemanasCumpridasResponse consultarSemanas(UUID usuarioId) {
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        List<LocalDate> cumpridas = semanasCumpridas(usuarioId, hoje);
        LocalDate primeira = PeriodoBRT.segundaDaSemana(hoje).minusWeeks(SEMANAS_NA_FAIXA);
        return new SemanasCumpridasResponse(cumpridas.size(), IntStream.range(0, SEMANAS_NA_FAIXA)
                .mapToObj(primeira::plusWeeks)
                .map(inicio -> new SemanaCumprida(inicio, cumpridas.contains(inicio)))
                .toList());
    }

    /** Segundas-feiras das semanas cumpridas até {@code hoje}, em ordem crescente. */
    @Transactional(readOnly = true)
    public List<LocalDate> semanasCumpridas(UUID usuarioId, LocalDate hoje) {
        return SemanasCumpridas.calcular(marcoRepository.somarMinutosPlanejados(usuarioId), hoje);
    }
}
