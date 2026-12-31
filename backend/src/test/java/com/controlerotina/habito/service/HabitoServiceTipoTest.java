package com.controlerotina.habito.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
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
import com.controlerotina.habito.dto.AtualizarHabitoRequest;
import com.controlerotina.habito.dto.CriarHabitoRequest;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.entity.TipoHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.shared.exception.CamposIncompativeisHabitoException;
import com.controlerotina.shared.exception.MetaDiariaInvalidaException;
import com.controlerotina.shared.exception.TipoHabitoImutavelException;
import com.controlerotina.shared.exception.UnidadeHabitoInvalidaException;
import com.controlerotina.tag.service.TagVinculoService;

@ExtendWith(MockitoExtension.class)
class HabitoServiceTipoTest {

    private static final Instant AGORA = Instant.parse("2026-10-20T12:00:00Z");
    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID HABITO_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final Set<DiaSemana> DIAS = Set.of(DiaSemana.SEGUNDA);

    @Mock
    HabitoRepository habitoRepository;
    @Mock
    HabitoStreakService habitoStreakService;
    @Mock
    TagVinculoService tagVinculoService;
    @Mock
    ObjetivoVinculoService objetivoVinculoService;

    private HabitoService service;

    @BeforeEach
    void setUp() {
        service = new HabitoService(habitoRepository, habitoStreakService, tagVinculoService,
                objetivoVinculoService, Clock.fixed(AGORA, ZoneOffset.UTC));
        lenient().when(habitoRepository.findMaxOrdemAtivos(USUARIO)).thenReturn(-1);
        lenient().when(habitoRepository.save(any(Habito.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(tagVinculoService.substituirTagsHabito(any(), any(), any())).thenReturn(List.of());
        lenient().when(objetivoVinculoService.substituirObjetivosHabito(any(), any(), any())).thenReturn(List.of());
        lenient().when(tagVinculoService.listarTagsHabito(any())).thenReturn(List.of());
        lenient().when(objetivoVinculoService.listarObjetivosHabito(any())).thenReturn(List.of());
    }

    private static CriarHabitoRequest criar(TipoHabito tipo, Integer duracao, String unidade, Integer meta) {
        return new CriarHabitoRequest("Ler", null, tipo, duracao, unidade, meta, DIAS, null, null, null, null);
    }

    private static AtualizarHabitoRequest atualizar(TipoHabito tipo, Integer duracao, String unidade, Integer meta) {
        return new AtualizarHabitoRequest(null, null, duracao, null, null, false, null, false, null, false, null, false,
                tipo, unidade, meta);
    }

    private static Habito metricaExistente() {
        return Habito.metrica(HABITO_ID, USUARIO, "Ler", null, "páginas", 20, DIAS, null, AGORA, AGORA);
    }

    private static Habito tempoExistente() {
        return new Habito(HABITO_ID, USUARIO, "Correr", null, 30, DIAS, null, StatusHabito.ATIVO, 0, 0, AGORA, AGORA);
    }

    @Test
    void deveCriarComoTempoQuandoTipoAusente() {
        var resposta = service.criar(USUARIO, criar(null, 30, null, null));

        assertThat(resposta.tipo()).isEqualTo(TipoHabito.TEMPO);
        assertThat(resposta.duracaoMinutos()).isEqualTo(30);
        assertThat(resposta.unidade()).isNull();
        assertThat(resposta.metaDiaria()).isNull();
    }

    @Test
    void deveCriarHabitoMetricaValidoSemDuracao() {
        var resposta = service.criar(USUARIO, criar(TipoHabito.METRICA, null, " páginas ", 20));

        assertThat(resposta.tipo()).isEqualTo(TipoHabito.METRICA);
        assertThat(resposta.unidade()).isEqualTo("páginas");
        assertThat(resposta.metaDiaria()).isEqualTo(20);
        assertThat(resposta.duracaoMinutos()).isNull();
    }

    @Test
    void deveRejeitarMetaZeroNegativaOuAcimaDoMaximoComMetaMaxima() {
        for (Integer meta : new Integer[] {0, -3, 100_001, null}) {
            assertThatThrownBy(() -> service.criar(USUARIO, criar(TipoHabito.METRICA, null, "págs", meta)))
                    .isInstanceOfSatisfying(MetaDiariaInvalidaException.class, ex -> {
                        assertThat(ex.getBody().getTitle()).isEqualTo("Alvo diário inválido");
                        assertThat(ex.getBody().getDetail()).isEqualTo("Informe um alvo entre 1 e 100000.");
                        assertThat(ex.getBody().getProperties()).containsEntry("metaMaxima", 100_000);
                    });
        }
        verify(habitoRepository, never()).save(any());
    }

    @Test
    void deveAceitarMetaNosLimites() {
        assertThat(service.criar(USUARIO, criar(TipoHabito.METRICA, null, "x", 1)).metaDiaria()).isEqualTo(1);
        assertThat(service.criar(USUARIO, criar(TipoHabito.METRICA, null, "x", 100_000)).metaDiaria())
                .isEqualTo(100_000);
    }

    @Test
    void deveRejeitarCamposMisturadosNosDoisTipos() {
        assertThatThrownBy(() -> service.criar(USUARIO, criar(TipoHabito.METRICA, 30, "págs", 20)))
                .isInstanceOf(CamposIncompativeisHabitoException.class);
        assertThatThrownBy(() -> service.criar(USUARIO, criar(TipoHabito.TEMPO, 30, null, 20)))
                .isInstanceOf(CamposIncompativeisHabitoException.class);
        assertThatThrownBy(() -> service.criar(USUARIO, criar(TipoHabito.TEMPO, 30, "págs", null)))
                .isInstanceOf(CamposIncompativeisHabitoException.class);
        assertThatThrownBy(() -> service.criar(USUARIO, criar(TipoHabito.TEMPO, null, null, null)))
                .isInstanceOf(CamposIncompativeisHabitoException.class);
        verify(habitoRepository, never()).save(any());
    }

    @Test
    void deveRejeitarUnidadeEmBrancoOuComMaisDeTrintaCaracteres() {
        assertThatThrownBy(() -> service.criar(USUARIO, criar(TipoHabito.METRICA, null, "   ", 20)))
                .isInstanceOf(UnidadeHabitoInvalidaException.class);
        assertThatThrownBy(() -> service.criar(USUARIO, criar(TipoHabito.METRICA, null, null, 20)))
                .isInstanceOf(UnidadeHabitoInvalidaException.class);
        assertThatThrownBy(() -> service.criar(USUARIO, criar(TipoHabito.METRICA, null, "x".repeat(31), 20)))
                .isInstanceOf(UnidadeHabitoInvalidaException.class);
        verify(habitoRepository, never()).save(any());
    }

    @Test
    void deveRejeitarTrocaDeTipoSemAlterarOHabito() {
        Habito tempo = tempoExistente();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(tempo));

        assertThatThrownBy(() -> service.atualizar(USUARIO, HABITO_ID, atualizar(TipoHabito.METRICA, null, null, null)))
                .isInstanceOfSatisfying(TipoHabitoImutavelException.class,
                        ex -> assertThat(ex.getBody().getTitle()).isEqualTo("Tipo do hábito não pode mudar"));
        assertThat(tempo.getTipo()).isEqualTo(TipoHabito.TEMPO);
        assertThat(tempo.getDuracaoMinutos()).isEqualTo(30);
    }

    @Test
    void deveAceitarMesmoTipoNaAtualizacaoEEditarMetaDeMetrica() {
        Habito metrica = metricaExistente();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(metrica));

        var resposta = service.atualizar(USUARIO, HABITO_ID, atualizar(TipoHabito.METRICA, null, "folhas", 30));

        assertThat(resposta.metaDiaria()).isEqualTo(30);
        assertThat(resposta.unidade()).isEqualTo("folhas");
    }

    @Test
    void deveRejeitarMetaInvalidaEDuracaoNaAtualizacaoDeMetrica() {
        Habito metrica = metricaExistente();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(metrica));

        assertThatThrownBy(() -> service.atualizar(USUARIO, HABITO_ID, atualizar(null, null, null, 0)))
                .isInstanceOf(MetaDiariaInvalidaException.class);
        assertThatThrownBy(() -> service.atualizar(USUARIO, HABITO_ID, atualizar(null, 30, null, null)))
                .isInstanceOf(CamposIncompativeisHabitoException.class);
        assertThat(metrica.getMetaDiaria()).isEqualTo(20);
    }

    @Test
    void deveRejeitarUnidadeOuMetaEmHabitoDeTempoNaAtualizacao() {
        Habito tempo = tempoExistente();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(tempo));

        assertThatThrownBy(() -> service.atualizar(USUARIO, HABITO_ID, atualizar(null, null, "págs", null)))
                .isInstanceOf(CamposIncompativeisHabitoException.class);
        assertThatThrownBy(() -> service.atualizar(USUARIO, HABITO_ID, atualizar(null, null, null, 10)))
                .isInstanceOf(CamposIncompativeisHabitoException.class);
        assertThat(tempo.getUnidade()).isNull();
    }

    @Test
    void habitoDeTempoExistenteContinuaIgualAoAtualizarDuracao() {
        Habito tempo = tempoExistente();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(tempo));

        var resposta = service.atualizar(USUARIO, HABITO_ID, atualizar(null, 45, null, null));

        assertThat(resposta.tipo()).isEqualTo(TipoHabito.TEMPO);
        assertThat(resposta.duracaoMinutos()).isEqualTo(45);
    }
}
