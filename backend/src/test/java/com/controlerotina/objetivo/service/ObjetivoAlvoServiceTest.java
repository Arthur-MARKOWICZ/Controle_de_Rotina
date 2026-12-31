package com.controlerotina.objetivo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.habito.entity.HabitoMetricaDia;
import com.controlerotina.habito.repository.HabitoFonteLinha;
import com.controlerotina.habito.repository.HabitoMetricaDiaRepository;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.objetivo.dto.AlvoEvolucaoResponse;
import com.controlerotina.objetivo.dto.FonteAlvo;
import com.controlerotina.objetivo.dto.PontoAlvoResponse;
import com.controlerotina.objetivo.dto.RitmoResponse;
import com.controlerotina.objetivo.dto.SituacaoRitmo;
import com.controlerotina.objetivo.dto.ObjetivoAlvoResponse;
import com.controlerotina.objetivo.entity.Objetivo;
import com.controlerotina.objetivo.entity.ObjetivoHabito;
import com.controlerotina.objetivo.entity.ObjetivoLancamento;
import com.controlerotina.objetivo.repository.ObjetivoHabitoRepository;
import com.controlerotina.objetivo.repository.ObjetivoLancamentoRepository;

@ExtendWith(MockitoExtension.class)
class ObjetivoAlvoServiceTest {

    /** 10/03/2027 23:30 em BRT, já 11/03 em UTC. */
    private static final Instant AGORA = Instant.parse("2027-03-11T02:30:00Z");
    private static final Instant CRIADA = Instant.parse("2026-12-01T12:00:00Z");
    private static final LocalDate HOJE = LocalDate.of(2027, 3, 10);
    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID META = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    private static final UUID HABITO = UUID.fromString("11111111-1111-1111-1111-111111111111");
    /** Hábito vinculado em 10/01/2027 (BRT). */
    private static final Instant VINCULADO = Instant.parse("2027-01-10T15:00:00Z");

    @Mock
    ObjetivoLancamentoRepository lancamentoRepository;
    @Mock
    HabitoMetricaDiaRepository metricaDiaRepository;
    @Mock
    HabitoRepository habitoRepository;
    @Mock
    ObjetivoHabitoRepository objetivoHabitoRepository;

    @Test
    void deveSomarOsLancamentosDoPeriodoComPercentualPisado() {
        Objetivo meta = meta(12, null, null);
        lancamentos(meta, lancamento(meta, HOJE, 4), lancamento(meta, HOJE.minusDays(40), 1));

        assertThat(calcular(meta)).isEqualTo(new ObjetivoAlvoResponse(
                12, "livros", FonteAlvo.MANUAL, null, null, false, 5, 41, null));
    }

    @Test
    void deveContarSoDoInicioAteOMenorEntreHojeEPrazo() {
        Objetivo meta = meta(100, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28));
        lancamentos(meta,
                lancamento(meta, LocalDate.of(2027, 1, 31), 1),
                lancamento(meta, LocalDate.of(2027, 2, 1), 2),
                lancamento(meta, LocalDate.of(2027, 2, 28), 4),
                lancamento(meta, LocalDate.of(2027, 3, 1), 8));

        assertThat(calcular(meta).avanco()).isEqualTo(6);
    }

    @Test
    void naoDeveContarDiaDeAmanhaEmUtcQueAindaEHojeEmBrt() {
        Objetivo meta = meta(100, null, null);
        lancamentos(meta, lancamento(meta, HOJE, 1), lancamento(meta, HOJE.plusDays(1), 2));

        assertThat(calcular(meta).avanco()).isEqualTo(1);
    }

    @Test
    void devePararNoDiaDoEncerramento() {
        Objetivo meta = meta(100, null, null);
        meta.concluir(Instant.parse("2027-03-08T12:00:00Z"));
        lancamentos(meta,
                lancamento(meta, LocalDate.of(2027, 3, 8), 3),
                lancamento(meta, LocalDate.of(2027, 3, 9), 5));

        assertThat(calcular(meta).avanco()).isEqualTo(3);
    }

    @Test
    void deveSomarAcimaDeIntSemEstourar() {
        Objetivo meta = meta(10_000_000, null, null);
        List<ObjetivoLancamento> muitos = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            muitos.add(lancamento(meta, HOJE, 10_000_000));
        }
        lancamentos(meta, muitos.toArray(ObjetivoLancamento[]::new));

        ObjetivoAlvoResponse alvo = calcular(meta);

        assertThat(alvo.avanco()).isEqualTo(3_000_000_000L);
        assertThat(alvo.percentual()).isEqualTo(100);
    }

    @Test
    void naoDeveArredondarPara100Quando199De200() {
        Objetivo meta = meta(200, null, null);
        lancamentos(meta, lancamento(meta, HOJE, 199));

        assertThat(calcular(meta).percentual()).isEqualTo(99);
    }

    @Test
    void deveInformarAvancoAcimaDoAlvoSemCorte() {
        Objetivo meta = meta(12, null, null);
        lancamentos(meta, lancamento(meta, HOJE, 13));

        assertThat(calcular(meta)).extracting(ObjetivoAlvoResponse::avanco, ObjetivoAlvoResponse::percentual)
                .containsExactly(13L, 100);
    }

    @Test
    void deveZerarAvancoDeMetaNaoIniciada() {
        Objetivo meta = meta(12, HOJE.plusDays(1), null);
        lancamentos(meta, lancamento(meta, HOJE, 3));

        assertThat(calcular(meta).avanco()).isZero();
    }

    @Test
    void naoDeveConsultarQuandoNenhumaMetaTemAlvoOuListaVazia() {
        Objetivo semAlvo = new Objetivo(META, USUARIO, "Meta", null, null, CRIADA);

        assertThat(service().calcularLote(List.of(semAlvo))).isEmpty();
        assertThat(service().calcularLote(List.of())).isEmpty();
        verifyNoInteractions(lancamentoRepository);
    }

    // ---------- fonte em hábito (#317) ----------

    @Test
    void deveSomarDoHabitoDesdeOInicioMesmoAntesDoVinculo() {
        Objetivo meta = metaDoHabito(500, LocalDate.of(2027, 1, 1), null);
        fonte(null);
        dias(dia(LocalDate.of(2027, 1, 5), 8), dia(LocalDate.of(2027, 1, 12), 6));

        assertThat(calcular(meta)).isEqualTo(new ObjetivoAlvoResponse(
                500, "km", FonteAlvo.HABITO, HABITO, "Correr", false, 14, 2, null));
        verifyNoInteractions(lancamentoRepository);
    }

    @Test
    void deveContarDesdeODiaDoVinculoQuandoNaoHaInicio() {
        Objetivo meta = metaDoHabito(500, null, null);
        fonte(null);
        vinculo(meta);
        dias(dia(LocalDate.of(2027, 1, 5), 8), dia(LocalDate.of(2027, 1, 10), 2), dia(LocalDate.of(2027, 1, 12), 6));

        assertThat(calcular(meta).avanco()).isEqualTo(8);
    }

    @Test
    void naoDeveSomarDepoisDoPrazoNemDoEncerramento() {
        Objetivo vencida = metaDoHabito(100, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 9));
        fonte(null);
        dias(dia(LocalDate.of(2027, 3, 9), 3), dia(HOJE, 5));
        assertThat(calcular(vencida).avanco()).isEqualTo(3);

        Objetivo encerrada = metaDoHabito(100, LocalDate.of(2027, 1, 1), null);
        encerrada.concluir(Instant.parse("2027-03-08T12:00:00Z"));
        assertThat(calcular(encerrada).avanco()).isZero();
    }

    @Test
    void deveManterSomaUnidadeETituloDeHabitoExcluido() {
        Objetivo meta = metaDoHabito(100, LocalDate.of(2027, 1, 1), null);
        fonte(Instant.parse("2027-03-01T12:00:00Z"));
        dias(dia(LocalDate.of(2027, 2, 1), 14));

        assertThat(calcular(meta))
                .extracting(ObjetivoAlvoResponse::avanco, ObjetivoAlvoResponse::unidade,
                        ObjetivoAlvoResponse::habitoTitulo, ObjetivoAlvoResponse::habitoExcluido)
                .containsExactly(14L, "km", "Correr", true);
    }

    @Test
    void deveZerarSomaDoHabitoEmMetaNaoIniciada() {
        Objetivo meta = metaDoHabito(100, HOJE.plusDays(1), null);
        fonte(null);

        assertThat(calcular(meta).avanco()).isZero();
        verifyNoInteractions(metricaDiaRepository);
    }

    // ---------- ritmo (#318) ----------

    @ParameterizedTest
    @CsvSource(textBlock = """
            # agora (UTC),          avanço, esperado, situação
            2027-01-01T15:00:00Z,   0,      0,        NO_RITMO
            2027-06-30T15:00:00Z,   5,      5,        NO_RITMO
            2027-07-02T15:00:00Z,   5,      6,        ATRASADA
            2027-12-31T15:00:00Z,   12,     12,       NO_RITMO
            2028-01-05T15:00:00Z,   11,     12,       ATRASADA
            # 01/07 02:30Z ainda é 30/06 em BRT
            2027-07-01T02:30:00Z,   5,      5,        NO_RITMO
            """)
    void deveCalcularORitmoPelosDiasDecorridos(Instant agora, int avanco, int esperado, SituacaoRitmo situacao) {
        Objetivo meta = meta(12, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31));
        if (avanco > 0) {
            lancamentos(meta, lancamento(meta, LocalDate.of(2027, 1, 1), avanco));
        }

        assertThat(service(agora).calcularLote(List.of(meta)).get(META).ritmo())
                .isEqualTo(new RitmoResponse(esperado, situacao));
    }

    @Test
    void deveContarODiaBissextoNoPeriodo() {
        // 2028 tem 366 dias: em 29/02 são 60 dias decorridos.
        Objetivo meta = meta(366, LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31));

        assertThat(service(Instant.parse("2028-02-29T15:00:00Z")).calcularLote(List.of(meta)).get(META).ritmo())
                .isEqualTo(new RitmoResponse(60, SituacaoRitmo.ATRASADA));
    }

    @Test
    void deveParaORitmoNoDiaDoEncerramento() {
        Objetivo meta = meta(365, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31));
        meta.concluir(Instant.parse("2027-01-10T15:00:00Z"));

        assertThat(calcular(meta).ritmo()).isEqualTo(new RitmoResponse(10, SituacaoRitmo.ATRASADA));
    }

    @Test
    void deveEsperarOAlvoInteiroNoPeriodoDeUmDia() {
        assertThat(calcular(meta(3, HOJE, HOJE)).ritmo()).isEqualTo(new RitmoResponse(3, SituacaoRitmo.ATRASADA));
    }

    @Test
    void naoDeveInformarRitmoSemInicioSemPrazoOuAntesDoInicio() {
        assertThat(calcular(meta(12, null, LocalDate.of(2027, 12, 31))).ritmo()).isNull();
        assertThat(calcular(meta(12, LocalDate.of(2027, 1, 1), null)).ritmo()).isNull();
        assertThat(calcular(meta(12, HOJE.plusDays(1), HOJE.plusDays(30))).ritmo()).isNull();
    }

    // ---------- evolução na unidade do alvo (#318) ----------

    @Test
    void deveAgruparPorDiaEAcumularAteOAvanco() {
        Objetivo meta = meta(12, null, null);
        lancamentos(meta,
                lancamento(meta, LocalDate.of(2027, 1, 20), 2),
                lancamento(meta, LocalDate.of(2027, 1, 10), 1),
                lancamento(meta, LocalDate.of(2027, 1, 10), 2));

        AlvoEvolucaoResponse evolucao = service().evolucao(meta);

        assertThat(evolucao).isEqualTo(new AlvoEvolucaoResponse(12, "livros", List.of(
                new PontoAlvoResponse(LocalDate.of(2027, 1, 10), 3, 3),
                new PontoAlvoResponse(LocalDate.of(2027, 1, 20), 2, 5))));
        assertThat(evolucao.pontos().getLast().acumulado()).isEqualTo(calcular(meta).avanco());
    }

    @Test
    void deveEvoluirDoHabitoSemDiasZeradosNemForaDoPeriodo() {
        Objetivo meta = metaDoHabito(100, LocalDate.of(2027, 1, 1), null);
        fonte(null);
        dias(dia(LocalDate.of(2026, 12, 31), 9), dia(LocalDate.of(2027, 1, 2), 0), dia(LocalDate.of(2027, 1, 3), 4));

        assertThat(service().evolucao(meta).pontos())
                .containsExactly(new PontoAlvoResponse(LocalDate.of(2027, 1, 3), 4, 4));
    }

    @Test
    void deveDevolverPontosVaziosSemAvancoENuloSemAlvo() {
        assertThat(service().evolucao(meta(12, null, null)).pontos()).isEmpty();
        assertThat(service().evolucao(new Objetivo(META, USUARIO, "Meta", null, null, CRIADA))).isNull();
    }

    private static Objetivo metaDoHabito(int valor, LocalDate inicio, LocalDate prazo) {
        Objetivo meta = new Objetivo(META, USUARIO, "Meta", null, prazo, CRIADA);
        meta.definirInicio(inicio);
        meta.definirAlvo(valor, null, HABITO);
        return meta;
    }

    private void fonte(Instant excluidoEm) {
        when(habitoRepository.listarFontes(any()))
                .thenReturn(List.of(new HabitoFonteLinha(HABITO, "Correr", "km", excluidoEm)));
    }

    private void vinculo(Objetivo meta) {
        when(objetivoHabitoRepository.findByObjetivoIdIn(any()))
                .thenReturn(List.of(new ObjetivoHabito(meta.getId(), HABITO, VINCULADO)));
    }

    private void dias(HabitoMetricaDia... dias) {
        when(metricaDiaRepository.findByHabitoIdInAndDataBetween(any(), any(), any())).thenReturn(List.of(dias));
    }

    private static HabitoMetricaDia dia(LocalDate data, int valor) {
        HabitoMetricaDia dia = new HabitoMetricaDia(UUID.randomUUID(), USUARIO, HABITO, data, 5, CRIADA);
        dia.atualizar(valor, 0, CRIADA);
        return dia;
    }

    private ObjetivoAlvoService service() {
        return service(AGORA);
    }

    private ObjetivoAlvoService service(Instant agora) {
        return new ObjetivoAlvoService(lancamentoRepository, metricaDiaRepository, habitoRepository,
                objetivoHabitoRepository, Clock.fixed(agora, ZoneOffset.UTC));
    }

    private ObjetivoAlvoResponse calcular(Objetivo meta) {
        Map<UUID, ObjetivoAlvoResponse> alvos = service().calcularLote(List.of(meta));
        return alvos.get(meta.getId());
    }

    private void lancamentos(Objetivo meta, ObjetivoLancamento... lancamentos) {
        when(lancamentoRepository.findByObjetivoIdIn(any())).thenReturn(List.of(lancamentos));
    }

    private static Objetivo meta(int valor, LocalDate inicio, LocalDate prazo) {
        Objetivo meta = new Objetivo(META, USUARIO, "Meta", null, prazo, CRIADA);
        meta.definirInicio(inicio);
        meta.definirAlvo(valor, "livros", null);
        return meta;
    }

    private static ObjetivoLancamento lancamento(Objetivo meta, LocalDate data, int valor) {
        return new ObjetivoLancamento(UUID.randomUUID(), USUARIO, meta.getId(), data, valor, CRIADA);
    }
}
