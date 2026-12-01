package com.controlerotina.habito.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.habito.entity.EstadoMetricaDia;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.HabitoMetricaDia;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoMetricaDiaRepository;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.shared.exception.DeltaMetricaInvalidoException;
import com.controlerotina.shared.exception.HabitoNaoElegivelException;
import com.controlerotina.shared.exception.HabitoNaoEncontradoException;
import com.controlerotina.shared.exception.HabitoNaoMetricaException;
import com.controlerotina.shared.exception.IntervaloCapacidadeInvalidoException;
import com.controlerotina.shared.exception.ValorMetricaInvalidoException;
import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;
import com.controlerotina.xp.XpMotor;
import com.controlerotina.xp.service.XpConcessaoService;

@ExtendWith(MockitoExtension.class)
class HabitoMetricaServiceTest {

    /** 20/10/2026 23:30 BRT (já 21/10 em UTC). */
    private static final Instant AGORA = Instant.parse("2026-10-21T02:30:00Z");
    private static final LocalDate HOJE = LocalDate.of(2026, 10, 20);
    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID HABITO_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final Set<DiaSemana> TODOS = Set.of(DiaSemana.values());

    @Mock
    HabitoRepository habitoRepository;
    @Mock
    HabitoMetricaDiaRepository metricaDiaRepository;
    @Mock
    UsuarioRepository usuarioRepository;
    @Mock
    XpConcessaoService xpConcessaoService;
    @Mock
    HabitoStreakService habitoStreakService;

    private HabitoMetricaService service;

    @BeforeEach
    void setUp() {
        service = new HabitoMetricaService(
                habitoRepository, metricaDiaRepository, usuarioRepository, xpConcessaoService,
                habitoStreakService, Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    private Habito metrica() {
        return Habito.metrica(HABITO_ID, USUARIO, "Ler", null, "páginas", 20, TODOS, null, AGORA, AGORA);
    }

    private void habitoEncontrado(Habito habito) {
        when(usuarioRepository.findByIdForUpdate(USUARIO))
                .thenReturn(Optional.of(new Usuario(USUARIO, "a@b.com", "h", "Ana", AGORA, AGORA)));
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));
    }

    private HabitoMetricaDia diaExistente(int valor) {
        HabitoMetricaDia dia = new HabitoMetricaDia(UUID.randomUUID(), USUARIO, HABITO_ID, HOJE, 20, AGORA);
        dia.atualizar(valor, XpMotor.xpMetricaDia(valor, 20), AGORA);
        when(metricaDiaRepository.findByHabitoIdAndData(HABITO_ID, HOJE)).thenReturn(Optional.of(dia));
        return dia;
    }

    private void xpAjustado(int anterior, int atual) {
        when(xpConcessaoService.ajustarXpMetricaDia(eq(USUARIO), any(), anyInt()))
                .thenReturn(new XpConcessaoService.AjusteMetrica(anterior, atual, atual, XpMotor.progresso(atual)));
    }

    @Test
    void deveLancarAbaixoDaMetaComoParcialUsandoDataBrtNaMeiaNoite() {
        habitoEncontrado(metrica());
        when(metricaDiaRepository.findByHabitoIdAndData(HABITO_ID, HOJE)).thenReturn(Optional.empty());
        when(metricaDiaRepository.save(any(HabitoMetricaDia.class))).thenAnswer(i -> i.getArgument(0));
        xpAjustado(0, 6);

        var resposta = service.lancar(USUARIO, HABITO_ID, 12);

        assertThat(resposta.data()).isEqualTo(HOJE);
        assertThat(resposta.valor()).isEqualTo(12);
        assertThat(resposta.metaDia()).isEqualTo(20);
        assertThat(resposta.estado()).isEqualTo(EstadoMetricaDia.PARCIAL);
        assertThat(resposta.superou()).isFalse();
        assertThat(resposta.xpDoDia()).isEqualTo(6);
        assertThat(resposta.xpAnterior()).isZero();
        verify(xpConcessaoService).ajustarXpMetricaDia(eq(USUARIO), any(), eq(6));
        verify(habitoStreakService).recalcularMetrica(any(Habito.class), eq(HOJE));
    }

    @Test
    void deveLancarAcimaDaMetaComoCompletoESuperou() {
        habitoEncontrado(metrica());
        diaExistente(18);
        xpAjustado(9, 10);

        var resposta = service.lancar(USUARIO, HABITO_ID, 7);

        assertThat(resposta.valor()).isEqualTo(25);
        assertThat(resposta.estado()).isEqualTo(EstadoMetricaDia.COMPLETO);
        assertThat(resposta.superou()).isTrue();
        verify(xpConcessaoService).ajustarXpMetricaDia(eq(USUARIO), any(), eq(10));
    }

    @Test
    void deveDesfazerAlemDeZeroSemFicarNegativoERemoverXp() {
        habitoEncontrado(metrica());
        diaExistente(3);
        xpAjustado(2, 0);

        var resposta = service.lancar(USUARIO, HABITO_ID, -10);

        assertThat(resposta.valor()).isZero();
        assertThat(resposta.estado()).isEqualTo(EstadoMetricaDia.VAZIO);
        verify(xpConcessaoService).ajustarXpMetricaDia(eq(USUARIO), any(), eq(0));
    }

    @Test
    void naoDevePersistirLinhaQuandoDiaVazioRecebeDeltaNegativo() {
        habitoEncontrado(metrica());
        when(metricaDiaRepository.findByHabitoIdAndData(HABITO_ID, HOJE)).thenReturn(Optional.empty());
        when(usuarioRepository.findById(USUARIO))
                .thenReturn(Optional.of(new Usuario(USUARIO, "a@b.com", "h", "Ana", AGORA, AGORA)));

        var resposta = service.lancar(USUARIO, HABITO_ID, -5);

        assertThat(resposta.valor()).isZero();
        assertThat(resposta.estado()).isEqualTo(EstadoMetricaDia.VAZIO);
        verify(metricaDiaRepository, never()).save(any());
        verifyNoInteractions(xpConcessaoService, habitoStreakService);
    }

    @Test
    void deveRejeitarDeltaZeroComDeltaMetricaInvalido() {
        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, 0))
                .isInstanceOf(DeltaMetricaInvalidoException.class);
        verifyNoInteractions(metricaDiaRepository, xpConcessaoService);
    }

    @Test
    void deveRejeitarDeltaComModuloAcimaDeCemMilEDeltaNulo() {
        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, 100_001))
                .isInstanceOf(DeltaMetricaInvalidoException.class);
        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, -100_001))
                .isInstanceOf(DeltaMetricaInvalidoException.class);
        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, null))
                .isInstanceOf(DeltaMetricaInvalidoException.class);
        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void deveRecusarHabitoDeTempoComoNaoMetrica() {
        Habito tempo = new Habito(HABITO_ID, USUARIO, "Correr", null, 30, TODOS, null, StatusHabito.ATIVO, 0, 0,
                AGORA, AGORA);
        habitoEncontrado(tempo);

        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, 5)).isInstanceOf(HabitoNaoMetricaException.class);
        verifyNoInteractions(xpConcessaoService);
    }

    @Test
    void deveRetornarNaoEncontradoParaHabitoDeOutroUsuarioOuRemovido() {
        when(usuarioRepository.findByIdForUpdate(USUARIO))
                .thenReturn(Optional.of(new Usuario(USUARIO, "a@b.com", "h", "Ana", AGORA, AGORA)));
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, 5))
                .isInstanceOf(HabitoNaoEncontradoException.class);

        Habito removido = metrica();
        removido.softDelete(AGORA);
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(removido));
        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, 5))
                .isInstanceOf(HabitoNaoEncontradoException.class);
        verifyNoInteractions(xpConcessaoService);
    }

    @Test
    void deveRecusarHabitoPausadoOuForaDoDiaDaSemana() {
        Habito pausado = metrica();
        pausado.pausar(AGORA);
        habitoEncontrado(pausado);
        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, 5)).isInstanceOf(HabitoNaoElegivelException.class);

        Habito quarta = Habito.metrica(HABITO_ID, USUARIO, "Ler", null, "páginas", 20, Set.of(DiaSemana.QUARTA), null,
                AGORA, AGORA);
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(quarta));
        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, 5)).isInstanceOf(HabitoNaoElegivelException.class);
        verifyNoInteractions(xpConcessaoService, habitoStreakService);
    }

    @Test
    void deveDefinirValorAbsolutoERecalcularEstado() {
        habitoEncontrado(metrica());
        diaExistente(5);
        xpAjustado(3, 10);

        var resposta = service.definirValor(USUARIO, HABITO_ID, 20);

        assertThat(resposta.valor()).isEqualTo(20);
        assertThat(resposta.estado()).isEqualTo(EstadoMetricaDia.COMPLETO);
        assertThat(resposta.superou()).isFalse();
    }

    @Test
    void deveRejeitarValorNegativoOuNuloOuAcimaDoTeto() {
        assertThatThrownBy(() -> service.definirValor(USUARIO, HABITO_ID, -1))
                .isInstanceOf(ValorMetricaInvalidoException.class);
        assertThatThrownBy(() -> service.definirValor(USUARIO, HABITO_ID, null))
                .isInstanceOf(ValorMetricaInvalidoException.class);
        assertThatThrownBy(() -> service.definirValor(USUARIO, HABITO_ID, HabitoMetricaService.VALOR_MAXIMO + 1))
                .isInstanceOf(ValorMetricaInvalidoException.class);
        verifyNoInteractions(metricaDiaRepository);
    }

    @Test
    void deveRejeitarLancamentoQueEstouraOTetoSemAlterarODia() {
        habitoEncontrado(metrica());
        diaExistente(HabitoMetricaService.VALOR_MAXIMO);

        assertThatThrownBy(() -> service.lancar(USUARIO, HABITO_ID, 1))
                .isInstanceOf(ValorMetricaInvalidoException.class);
        verifyNoInteractions(xpConcessaoService);
    }

    @Test
    void deveManterMetaDoDiaGravadaMesmoComMetaDoHabitoEditada() {
        Habito habito = metrica();
        habito.atualizarMetrica(null, 10, AGORA);
        habitoEncontrado(habito);
        diaExistente(15); // linha do dia guarda meta_dia = 20
        xpAjustado(8, 9);

        var resposta = service.lancar(USUARIO, HABITO_ID, 1);

        assertThat(resposta.metaDia()).isEqualTo(20);
        assertThat(resposta.estado()).isEqualTo(EstadoMetricaDia.PARCIAL);
    }

    @Test
    void historicoDeveRejeitarSoDataDeEIntervaloInvertidoEMaiorQue366() {
        LocalDate d = LocalDate.of(2026, 10, 1);
        assertThatThrownBy(() -> service.historico(USUARIO, HABITO_ID, d, null))
                .isInstanceOf(IntervaloCapacidadeInvalidoException.class);
        assertThatThrownBy(() -> service.historico(USUARIO, HABITO_ID, d, d.minusDays(1)))
                .isInstanceOf(IntervaloCapacidadeInvalidoException.class);
        assertThatThrownBy(() -> service.historico(USUARIO, HABITO_ID, d, d.plusDays(366)))
                .isInstanceOf(IntervaloCapacidadeInvalidoException.class);
        verifyNoInteractions(habitoRepository);
    }

    @Test
    void historicoDeveUsarUltimos84DiasEMapearEstadoESuperou() {
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(metrica()));
        HabitoMetricaDia dia = new HabitoMetricaDia(UUID.randomUUID(), USUARIO, HABITO_ID, HOJE, 20, AGORA);
        dia.atualizar(25, 10, AGORA);
        when(metricaDiaRepository.findByHabitoIdAndDataBetweenAndValorGreaterThanOrderByDataDesc(
                HABITO_ID, HOJE.minusDays(83), HOJE, 0)).thenReturn(List.of(dia));

        var itens = service.historico(USUARIO, HABITO_ID, null, null);

        assertThat(itens).hasSize(1);
        assertThat(itens.get(0).estado()).isEqualTo(EstadoMetricaDia.COMPLETO);
        assertThat(itens.get(0).superou()).isTrue();
        assertThat(itens.get(0).xp()).isEqualTo(10);
    }

    @Test
    void historicoDeveRecusarHabitoDeTempo() {
        Habito tempo = new Habito(HABITO_ID, USUARIO, "Correr", null, 30, TODOS, null, StatusHabito.ATIVO, 0, 0,
                AGORA, AGORA);
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(tempo));

        assertThatThrownBy(() -> service.historico(USUARIO, HABITO_ID, null, null))
                .isInstanceOf(HabitoNaoMetricaException.class);
    }
}
