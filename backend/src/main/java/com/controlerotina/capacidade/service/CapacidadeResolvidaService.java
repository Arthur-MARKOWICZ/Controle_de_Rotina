package com.controlerotina.capacidade.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.capacidade.dto.CapacidadeResolvidaResponse;
import com.controlerotina.capacidade.entity.CapacidadeOverride;
import com.controlerotina.capacidade.entity.CapacidadeSemanal;
import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.capacidade.entity.JanelaHorario;
import com.controlerotina.capacidade.entity.OrigemCapacidade;
import com.controlerotina.capacidade.repository.CapacidadeOverrideRepository;
import com.controlerotina.capacidade.repository.CapacidadeSemanalRepository;
import com.controlerotina.capacidade.repository.JanelaHorarioRepository;
import com.controlerotina.integracao.google.entity.GoogleCalendarOcupacao;
import com.controlerotina.integracao.google.repository.GoogleCalendarOcupacaoRepository;
import com.controlerotina.shared.exception.IntervaloCapacidadeInvalidoException;

@Service
public class CapacidadeResolvidaService {

    static final int INTERVALO_MAXIMO_DIAS = 31;

    private final CapacidadeOverrideRepository capacidadeOverrideRepository;
    private final CapacidadeSemanalRepository capacidadeSemanalRepository;

    private final GoogleCalendarOcupacaoRepository ocupacaoRepository;

    private final JanelaHorarioRepository janelaHorarioRepository;

    public CapacidadeResolvidaService(
            CapacidadeOverrideRepository capacidadeOverrideRepository,
            CapacidadeSemanalRepository capacidadeSemanalRepository,
            GoogleCalendarOcupacaoRepository ocupacaoRepository,
            JanelaHorarioRepository janelaHorarioRepository
    ) {
        this.capacidadeOverrideRepository = capacidadeOverrideRepository;
        this.capacidadeSemanalRepository = capacidadeSemanalRepository;
        this.ocupacaoRepository = ocupacaoRepository;
        this.janelaHorarioRepository = janelaHorarioRepository;
    }

    @Transactional(readOnly = true)
    public List<CapacidadeResolvidaResponse> resolver(UUID usuarioId, LocalDate dataDe, LocalDate dataAte) {
        if (dataDe == null || dataAte == null) {
            throw new IntervaloCapacidadeInvalidoException("dataDe e dataAte são obrigatórios.");
        }
        if (dataAte.isBefore(dataDe)) {
            throw new IntervaloCapacidadeInvalidoException("dataAte deve ser maior ou igual a dataDe.");
        }
        if (ChronoUnit.DAYS.between(dataDe, dataAte) + 1 > INTERVALO_MAXIMO_DIAS) {
            throw new IntervaloCapacidadeInvalidoException(
                    "Intervalo máximo permitido é de " + INTERVALO_MAXIMO_DIAS + " dias."
            );
        }

        Map<LocalDate, CapacidadeOverride> overrides = capacidadeOverrideRepository
                .findByUsuarioIdAndAtivoTrueAndDataBetweenOrderByDataAsc(usuarioId, dataDe, dataAte)
                .stream()
                .collect(Collectors.toMap(CapacidadeOverride::getData, Function.identity()));

        Map<DiaSemana, CapacidadeSemanal> semanais = capacidadeSemanalRepository
                .findByUsuarioIdAndAtivoTrueOrderByDiaSemanaAsc(usuarioId)
                .stream()
                .collect(Collectors.toMap(CapacidadeSemanal::getDiaSemana, Function.identity()));

        Map<LocalDate, Integer> ocupados = ocupacaoRepository.buscarAtivasDoUsuario(usuarioId, dataDe, dataAte)
                .stream()
                .collect(Collectors.toMap(GoogleCalendarOcupacao::getData, GoogleCalendarOcupacao::getMinutos));

        Map<DiaSemana, Integer> minutosDeJanela = janelaHorarioRepository.findByUsuarioId(usuarioId)
                .stream()
                .collect(Collectors.groupingBy(JanelaHorario::getDiaSemana, Collectors.summingInt(
                        j -> (int) Duration.between(j.getInicio(), j.getFim()).toMinutes())));

        List<CapacidadeResolvidaResponse> resultado = new ArrayList<>();
        for (LocalDate data = dataDe; !data.isAfter(dataAte); data = data.plusDays(1)) {
            CapacidadeOverride override = overrides.get(data);
            CapacidadeSemanal semanal = semanais.get(DiaSemana.de(data));
            Integer horas = null;
            OrigemCapacidade origem = OrigemCapacidade.VAZIO;
            if (override != null) {
                horas = override.getHoras();
                origem = OrigemCapacidade.OVERRIDE;
            } else if (semanal != null) {
                horas = semanal.getHoras();
                origem = OrigemCapacidade.SEMANAL;
            }
            // Informa o que de fato saiu do dia: nunca mais que a capacidade declarada.
            int descontados = 0;
            int foraDasJanelas = 0;
            if (horas != null) {
                int declarados = horas * 60;
                int ocupado = ocupados.getOrDefault(data, 0);
                Integer janelas = minutosDeJanela.get(DiaSemana.de(data));
                if (janelas == null) {
                    descontados = Math.min(ocupado, declarados);
                } else {
                    // Em dia com janela, o compromisso consome as janelas, não as horas declaradas.
                    int semOcupacao = Math.min(declarados, janelas);
                    descontados = semOcupacao - Math.min(declarados, Math.max(0, janelas - ocupado));
                    foraDasJanelas = declarados - semOcupacao;
                }
            }
            resultado.add(new CapacidadeResolvidaResponse(data, horas, origem, descontados, foraDasJanelas));
        }
        return resultado;
    }
}
