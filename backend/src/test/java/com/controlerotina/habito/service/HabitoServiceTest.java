package com.controlerotina.habito.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.habito.dto.AtualizarHabitoRequest;
import com.controlerotina.habito.dto.CriarHabitoRequest;
import com.controlerotina.shared.exception.HabitoJaAtivoException;
import com.controlerotina.shared.exception.HabitoTituloDuplicadoException;
import com.controlerotina.shared.exception.HabitoJaPausadoException;
import com.controlerotina.shared.exception.HabitoNaoEncontradoException;
import com.controlerotina.objetivo.service.ObjetivoVinculoService;
import com.controlerotina.tag.service.TagVinculoService;

@ExtendWith(MockitoExtension.class)
class HabitoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-10-20T12:00:00Z");
    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID HABITO_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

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
        service = new HabitoService(
                habitoRepository,
                habitoStreakService,
                tagVinculoService,
                objetivoVinculoService,
                Clock.fixed(AGORA, ZoneOffset.UTC)
        );
    }

    @Test
    void devePausarHabitoAtivo() {
        Habito habito = habitoAtivo();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));
        when(tagVinculoService.listarTagsHabito(HABITO_ID)).thenReturn(List.of());

        var resposta = service.pausar(USUARIO, HABITO_ID);

        assertThat(habito.getStatus()).isEqualTo(StatusHabito.PAUSADO);
        assertThat(resposta.status()).isEqualTo(StatusHabito.PAUSADO);
    }

    @Test
    void naoDevePausarHabitoJaPausado() {
        Habito habito = habitoAtivo();
        habito.pausar(AGORA);
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));

        assertThatThrownBy(() -> service.pausar(USUARIO, HABITO_ID))
                .isInstanceOf(HabitoJaPausadoException.class);
        assertThat(habito.getStatus()).isEqualTo(StatusHabito.PAUSADO);
    }

    @Test
    void naoDevePausarHabitoDeOutroUsuario() {
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.pausar(USUARIO, HABITO_ID))
                .isInstanceOf(HabitoNaoEncontradoException.class);
    }

    @Test
    void naoDevePausarHabitoDeletado() {
        Habito habito = habitoAtivo();
        habito.softDelete(AGORA);
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));

        assertThatThrownBy(() -> service.pausar(USUARIO, HABITO_ID))
                .isInstanceOf(HabitoNaoEncontradoException.class);
        assertThat(habito.getStatus()).isEqualTo(StatusHabito.ATIVO);
    }

    @Test
    void naoDeveReativarHabitoJaAtivo() {
        Habito habito = habitoAtivo();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));

        assertThatThrownBy(() -> service.reativar(USUARIO, HABITO_ID))
                .isInstanceOf(HabitoJaAtivoException.class);
        assertThat(habito.getStatus()).isEqualTo(StatusHabito.ATIVO);
    }

    @Test
    void naoDeveRestaurarHabitoAindaAtivo() {
        Habito habito = habitoAtivo();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));

        assertThatThrownBy(() -> service.restaurar(USUARIO, HABITO_ID))
                .isInstanceOf(HabitoNaoEncontradoException.class);
        assertThat(habito.isDeletado()).isFalse();
    }

    @Test
    void naoDeveExcluirHabitoDeOutroUsuario() {
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.excluir(USUARIO, HABITO_ID))
                .isInstanceOf(HabitoNaoEncontradoException.class);
        verify(habitoRepository, never()).save(any());
    }

    private static AtualizarHabitoRequest renomear(String titulo) {
        return new AtualizarHabitoRequest(titulo, null, null, null, null, false,
                null, false, null, false, null, false, null, null, null);
    }

    private void stubExisteOutro(boolean existe) {
        when(habitoRepository.existsByUsuarioIdAndTituloIgnoreCaseAndIdNotAndDeletedAtIsNull(
                eq(USUARIO), any(), eq(HABITO_ID))).thenReturn(existe);
    }

    @Test
    void deveRenomearHabitoParaTituloLivre() {
        Habito habito = habitoAtivo();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));
        stubExisteOutro(false);

        var resposta = service.atualizar(USUARIO, HABITO_ID, renomear("  Correr 5km "));

        assertThat(resposta.titulo()).isEqualTo("Correr 5km");
        assertThat(habito.getDuracaoMinutos()).isEqualTo(30);
    }

    @Test
    void devePermitirReenviarProprioTituloComOutraCaixa() {
        Habito habito = habitoAtivo();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));
        stubExisteOutro(false); // o IdNot exclui o próprio hábito

        service.atualizar(USUARIO, HABITO_ID, renomear("correr"));

        verify(habitoRepository).existsByUsuarioIdAndTituloIgnoreCaseAndIdNotAndDeletedAtIsNull(
                USUARIO, "correr", HABITO_ID);
        assertThat(habito.getTitulo()).isEqualTo("correr");
    }

    @Test
    void naoDeveChecarDuplicidadeQuandoAtualizacaoNaoTrazTitulo() {
        Habito habito = habitoAtivo();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));

        service.atualizar(USUARIO, HABITO_ID, renomear(null));

        verify(habitoRepository, never())
                .existsByUsuarioIdAndTituloIgnoreCaseAndIdNotAndDeletedAtIsNull(any(), any(), any());
        assertThat(habito.getTitulo()).isEqualTo("Correr");
    }

    @Test
    void deveCriarQuandoTituloLivre() {
        when(habitoRepository.existsByUsuarioIdAndTituloIgnoreCaseAndDeletedAtIsNull(USUARIO, "Ler"))
                .thenReturn(false);
        when(habitoRepository.save(any(Habito.class))).thenAnswer(i -> i.getArgument(0));

        var resposta = service.criar(USUARIO, novoHabito("Ler"));

        assertThat(resposta.titulo()).isEqualTo("Ler");
    }

    @Test
    void deveLancarTituloDuplicadoAoRenomearParaTituloDeOutroHabito() {
        Habito habito = habitoAtivo();
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.of(habito));
        stubExisteOutro(true);

        assertThatThrownBy(() -> service.atualizar(USUARIO, HABITO_ID, renomear("ler")))
                .isInstanceOfSatisfying(HabitoTituloDuplicadoException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(409);
                    assertThat(e.getBody().getTitle()).isEqualTo("Hábito já existe");
                    assertThat(e.getBody().getProperties()).containsEntry("titulo", "ler");
                });
        assertThat(habito.getTitulo()).isEqualTo("Correr");
    }

    @Test
    void deveLancarTituloDuplicadoAoCriarComTituloJaUsado() {
        when(habitoRepository.existsByUsuarioIdAndTituloIgnoreCaseAndDeletedAtIsNull(USUARIO, "LER"))
                .thenReturn(true);

        assertThatThrownBy(() -> service.criar(USUARIO, novoHabito("LER")))
                .isInstanceOf(HabitoTituloDuplicadoException.class);
        verify(habitoRepository, never()).save(any());
    }

    @Test
    void deveLancarNaoEncontradoAoRenomearHabitoDeOutroUsuarioSemChecarTitulo() {
        when(habitoRepository.findByIdAndUsuarioId(HABITO_ID, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.atualizar(USUARIO, HABITO_ID, renomear("Ler")))
                .isInstanceOf(HabitoNaoEncontradoException.class);
        verify(habitoRepository, never())
                .existsByUsuarioIdAndTituloIgnoreCaseAndIdNotAndDeletedAtIsNull(any(), any(), any());
    }

    private static CriarHabitoRequest novoHabito(String titulo) {
        return new CriarHabitoRequest(titulo, null, null, 30, null, null,
                Set.of(DiaSemana.TERCA), null, null, null, null);
    }

    private static Habito habitoAtivo() {
        return new Habito(
                HABITO_ID, USUARIO, "Correr", null, 30,
                Set.of(DiaSemana.TERCA), null, StatusHabito.ATIVO, 0, 0, AGORA, AGORA);
    }
}
