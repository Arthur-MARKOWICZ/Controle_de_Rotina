package com.controlerotina.habito.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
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
import org.springframework.http.HttpStatus;

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.habito.dto.AtualizarHabitoRequest;
import com.controlerotina.habito.dto.CriarHabitoRequest;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.shared.exception.AntecedenciaLembreteInvalidaException;
import com.controlerotina.shared.exception.LembreteSemHorarioException;
import com.controlerotina.tag.service.TagVinculoService;

@ExtendWith(MockitoExtension.class)
class HabitoServiceLembreteTest {

    private static final Instant AGORA = Instant.parse("2026-10-20T12:00:00Z");
    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID HABITO_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final Set<DiaSemana> DIAS = Set.of(DiaSemana.SEGUNDA);
    private static final LocalTime SETE = LocalTime.of(7, 0);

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

    private static CriarHabitoRequest criar(LocalTime horario, List<Integer> lembretes) {
        return new CriarHabitoRequest("Ler", null, null, 30, null, null, DIAS, horario, lembretes, null, null);
    }

    private static AtualizarHabitoRequest atualizar(boolean horarioPresente, LocalTime horario,
            boolean lembretesPresente, List<Integer> lembretes) {
        return new AtualizarHabitoRequest(null, null, null, null, horario, horarioPresente,
                lembretes, lembretesPresente, null, false, null, false, null, null, null);
    }

    private Habito existente(LocalTime horario, Integer... lembretes) {
        Habito h = new Habito(HABITO_ID, USUARIO, "Correr", null, 30, DIAS, horario, StatusHabito.ATIVO, 0, 0,
                AGORA, AGORA);
        h.definirLembretes(Set.of(lembretes));
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(h));
        return h;
    }

    @Test
    void deveCriarComLembretesOrdenadosEDeduplicados() {
        var r = service.criar(USUARIO, criar(SETE, List.of(10, 0, 10)));

        assertThat(r.lembretesMinutosAntes()).containsExactly(0, 10);
    }

    @Test
    void deveCriarComListaVaziaQuandoCampoNulo() {
        assertThat(service.criar(USUARIO, criar(null, null)).lembretesMinutosAntes()).isEmpty();
    }

    @Test
    void deveManterLembretesQuandoAtualizacaoOmiteCampo() {
        Habito h = existente(SETE, 5);

        service.atualizar(USUARIO, HABITO_ID, atualizar(false, null, false, null));

        assertThat(h.getLembretesMinutosAntes()).containsExactly(5);
    }

    @Test
    void deveRemoverLembretesQuandoAtualizacaoEnviaListaVazia() {
        Habito h = existente(SETE, 5);

        service.atualizar(USUARIO, HABITO_ID, atualizar(false, null, true, List.of()));

        assertThat(h.getLembretesMinutosAntes()).isEmpty();
    }

    @Test
    void deveLimparLembretesQuandoHorarioELimpadoSemEnviarLista() {
        Habito h = existente(SETE, 0, 5);

        service.atualizar(USUARIO, HABITO_ID, atualizar(true, null, false, null));

        assertThat(h.getHorarioPreferencial()).isNull();
        assertThat(h.getLembretesMinutosAntes()).isEmpty();
    }

    @Test
    void deveLancarLembreteSemHorarioNaCriacaoSemHorario() {
        assertThatThrownBy(() -> service.criar(USUARIO, criar(null, List.of(5))))
                .isExactlyInstanceOf(LembreteSemHorarioException.class)
                .extracting(e -> ((LembreteSemHorarioException) e).getBody().getTitle())
                .isEqualTo("Lembrete exige horário preferencial");
    }

    @Test
    void deveLancarLembreteSemHorarioQuandoLimpaHorarioEEnviaLembretes() {
        Habito h = existente(SETE, 5);

        assertThatThrownBy(() -> service.atualizar(USUARIO, HABITO_ID, atualizar(true, null, true, List.of(5))))
                .isExactlyInstanceOf(LembreteSemHorarioException.class);
        assertThat(h.getLembretesMinutosAntes()).containsExactly(5);
        assertThat(h.getHorarioPreferencial()).isEqualTo(SETE);
    }

    @Test
    void deveLancarAntecedenciaInvalidaParaValorFora() {
        assertThatThrownBy(() -> service.criar(USUARIO, criar(SETE, List.of(15))))
                .isExactlyInstanceOf(AntecedenciaLembreteInvalidaException.class)
                .satisfies(e -> {
                    var ex = (AntecedenciaLembreteInvalidaException) e;
                    assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getBody().getTitle()).isEqualTo("Antecedência de lembrete inválida");
                });
    }

    @Test
    void deveLancarAntecedenciaInvalidaParaNegativoENulo() {
        assertThatThrownBy(() -> service.criar(USUARIO, criar(SETE, List.of(-5))))
                .isExactlyInstanceOf(AntecedenciaLembreteInvalidaException.class);
        assertThatThrownBy(() -> service.criar(USUARIO, criar(SETE, java.util.Arrays.asList(5, null))))
                .isExactlyInstanceOf(AntecedenciaLembreteInvalidaException.class);
    }
}
