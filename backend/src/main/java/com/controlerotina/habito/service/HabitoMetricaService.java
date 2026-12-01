package com.controlerotina.habito.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.habito.HabitoMetricaDiaCalculo;
import com.controlerotina.habito.dto.HabitoMetricaHistoricoDiaResponse;
import com.controlerotina.habito.dto.MetricaDiaResponse;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.HabitoMetricaDia;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoMetricaDiaRepository;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.shared.exception.DeltaMetricaInvalidoException;
import com.controlerotina.shared.exception.HabitoNaoElegivelException;
import com.controlerotina.shared.exception.HabitoNaoEncontradoException;
import com.controlerotina.shared.exception.HabitoNaoMetricaException;
import com.controlerotina.shared.exception.MetaDiariaInvalidaException;
import com.controlerotina.shared.exception.ValorMetricaInvalidoException;
import com.controlerotina.shared.periodo.IntervaloDatas;
import com.controlerotina.usuario.repository.UsuarioRepository;
import com.controlerotina.xp.XpMotor;
import com.controlerotina.xp.dto.XpProgressoResponse;
import com.controlerotina.xp.service.XpConcessaoService;

/** Lançamentos do dia (BRT) de hábitos por quantidade: valor, XP vivo e sequência. */
@Service
public class HabitoMetricaService {

    /** Teto defensivo do valor do dia (evita estouro de inteiro com lançamentos repetidos). */
    public static final int VALOR_MAXIMO = 10_000_000;

    static final int DIAS_PADRAO = 84;
    static final int INTERVALO_MAXIMO_DIAS = 366;

    private final HabitoRepository habitoRepository;
    private final HabitoMetricaDiaRepository metricaDiaRepository;
    private final UsuarioRepository usuarioRepository;
    private final XpConcessaoService xpConcessaoService;
    private final HabitoStreakService habitoStreakService;
    private final Clock clock;

    public HabitoMetricaService(
            HabitoRepository habitoRepository,
            HabitoMetricaDiaRepository metricaDiaRepository,
            UsuarioRepository usuarioRepository,
            XpConcessaoService xpConcessaoService,
            HabitoStreakService habitoStreakService,
            Clock clock
    ) {
        this.habitoRepository = habitoRepository;
        this.metricaDiaRepository = metricaDiaRepository;
        this.usuarioRepository = usuarioRepository;
        this.xpConcessaoService = xpConcessaoService;
        this.habitoStreakService = habitoStreakService;
        this.clock = clock;
    }

    @Transactional
    public MetricaDiaResponse lancar(UUID usuarioId, UUID habitoId, Integer delta) {
        if (delta == null || delta == 0 || Math.abs((long) delta) > MetaDiariaInvalidaException.META_MAXIMA) {
            throw new DeltaMetricaInvalidoException();
        }
        return aplicar(usuarioId, habitoId, atual -> (long) atual + delta);
    }

    @Transactional
    public MetricaDiaResponse definirValor(UUID usuarioId, UUID habitoId, Integer valor) {
        if (valor == null || valor < 0 || valor > VALOR_MAXIMO) {
            throw new ValorMetricaInvalidoException();
        }
        return aplicar(usuarioId, habitoId, atual -> valor.longValue());
    }

    @Transactional(readOnly = true)
    public List<HabitoMetricaHistoricoDiaResponse> historico(
            UUID usuarioId,
            UUID habitoId,
            LocalDate dataDe,
            LocalDate dataAte
    ) {
        if (dataDe == null && dataAte == null) {
            dataAte = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
            dataDe = dataAte.minusDays(DIAS_PADRAO - 1L);
        }
        IntervaloDatas.validar(dataDe, dataAte, INTERVALO_MAXIMO_DIAS);
        Habito habito = habitoRepository.findByIdAndUsuarioId(habitoId, usuarioId)
                .orElseThrow(HabitoNaoEncontradoException::new);
        if (!habito.isMetrica()) {
            throw new HabitoNaoMetricaException();
        }
        return metricaDiaRepository
                .findByHabitoIdAndDataBetweenAndValorGreaterThanOrderByDataDesc(habitoId, dataDe, dataAte, 0)
                .stream()
                .map(m -> new HabitoMetricaHistoricoDiaResponse(
                        m.getData(),
                        m.getValor(),
                        m.getMetaDia(),
                        HabitoMetricaDiaCalculo.estado(m.getValor(), m.getMetaDia()),
                        HabitoMetricaDiaCalculo.superou(m.getValor(), m.getMetaDia()),
                        m.getXp()
                ))
                .toList();
    }

    private MetricaDiaResponse aplicar(
            UUID usuarioId,
            UUID habitoId,
            java.util.function.IntFunction<Long> novoValor
    ) {
        // Lock da linha do usuário: serializa todos os toques do usuário (XP e valor do dia).
        usuarioRepository.findByIdForUpdate(usuarioId).orElseThrow();
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        Habito habito = carregarElegivel(usuarioId, habitoId, hoje);

        HabitoMetricaDia dia = metricaDiaRepository.findByHabitoIdAndData(habitoId, hoje).orElse(null);
        int atual = dia == null ? 0 : dia.getValor();
        long calculado = Math.max(0L, novoValor.apply(atual));
        if (calculado > VALOR_MAXIMO) {
            throw new ValorMetricaInvalidoException();
        }
        int valor = (int) calculado;

        if (dia == null && valor == 0) {
            return respostaVazia(habito, hoje, usuarioId);
        }
        if (dia == null) {
            dia = metricaDiaRepository.save(new HabitoMetricaDia(
                    UUID.randomUUID(), usuarioId, habitoId, hoje, habito.getMetaDiaria(), clock.instant()));
        }
        int xp = XpMotor.xpMetricaDia(valor, dia.getMetaDia());
        dia.atualizar(valor, xp, clock.instant());
        metricaDiaRepository.saveAndFlush(dia);

        XpConcessaoService.AjusteMetrica ajuste = xpConcessaoService.ajustarXpMetricaDia(usuarioId, dia.getId(), xp);
        habitoStreakService.recalcularMetrica(habito, hoje);
        habitoRepository.save(habito);

        return new MetricaDiaResponse(
                habitoId,
                hoje,
                valor,
                dia.getMetaDia(),
                HabitoMetricaDiaCalculo.estado(valor, dia.getMetaDia()),
                HabitoMetricaDiaCalculo.superou(valor, dia.getMetaDia()),
                ajuste.xpAtual(),
                ajuste.xpAnterior(),
                habito.getStreakAtual(),
                habito.getMelhorStreak(),
                XpProgressoResponse.fromXpTotal(ajuste.xpTotal())
        );
    }

    private MetricaDiaResponse respostaVazia(Habito habito, LocalDate hoje, UUID usuarioId) {
        int xpTotal = usuarioRepository.findById(usuarioId).orElseThrow().getXpTotal();
        int meta = habito.getMetaDiaria();
        return new MetricaDiaResponse(
                habito.getId(),
                hoje,
                0,
                meta,
                HabitoMetricaDiaCalculo.estado(0, meta),
                false,
                0,
                0,
                habito.getStreakAtual(),
                habito.getMelhorStreak(),
                XpProgressoResponse.fromXpTotal(xpTotal)
        );
    }

    private Habito carregarElegivel(UUID usuarioId, UUID habitoId, LocalDate dia) {
        Habito habito = habitoRepository.findByIdAndUsuarioId(habitoId, usuarioId)
                .orElseThrow(HabitoNaoEncontradoException::new);
        if (habito.isDeletado()) {
            throw new HabitoNaoEncontradoException();
        }
        if (!habito.isMetrica()) {
            throw new HabitoNaoMetricaException();
        }
        if (habito.getStatus() != StatusHabito.ATIVO || !habito.getDiasSemana().contains(DiaSemana.de(dia))) {
            throw new HabitoNaoElegivelException(habitoId);
        }
        return habito;
    }
}
