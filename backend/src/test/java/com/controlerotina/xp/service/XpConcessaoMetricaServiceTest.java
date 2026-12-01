package com.controlerotina.xp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;
import com.controlerotina.xp.entity.TipoXpEvento;
import com.controlerotina.xp.entity.XpEvento;
import com.controlerotina.xp.repository.XpEventoRepository;

@ExtendWith(MockitoExtension.class)
class XpConcessaoMetricaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-10-27T12:00:00Z");
    private static final UUID USUARIO_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID DIA_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @Mock
    XpEventoRepository xpEventoRepository;
    @Mock
    UsuarioRepository usuarioRepository;

    private XpConcessaoService service;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        service = new XpConcessaoService(xpEventoRepository, usuarioRepository, Clock.fixed(AGORA, ZoneOffset.UTC));
        usuario = new Usuario(USUARIO_ID, "ana@email.com", "hash", "Ana", AGORA, AGORA);
    }

    private void usuarioComXp(int xp) {
        usuario.atualizarProgressoXp(xp, com.controlerotina.xp.XpMotor.progresso(xp).nivel(), AGORA);
        when(usuarioRepository.findByIdForUpdate(USUARIO_ID)).thenReturn(Optional.of(usuario));
    }

    private XpEvento evento(int quantidade) {
        return new XpEvento(UUID.randomUUID(), USUARIO_ID, TipoXpEvento.HABITO_METRICA_DIA, DIA_ID, quantidade, AGORA);
    }

    private void eventoExistente(XpEvento evento) {
        when(xpEventoRepository.findByTipoAndOrigemId(TipoXpEvento.HABITO_METRICA_DIA, DIA_ID))
                .thenReturn(Optional.ofNullable(evento));
    }

    @Test
    void deveCriarEventoESomarXpNoPrimeiroLancamento() {
        usuarioComXp(0);
        eventoExistente(null);

        var ajuste = service.ajustarXpMetricaDia(USUARIO_ID, DIA_ID, 5);

        assertThat(ajuste.xpAnterior()).isZero();
        assertThat(ajuste.xpAtual()).isEqualTo(5);
        assertThat(usuario.getXpTotal()).isEqualTo(5);
        verify(xpEventoRepository).save(any(XpEvento.class));
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void deveAtualizarEventoExistenteEAplicarDeltaPositivo() {
        usuarioComXp(5);
        XpEvento existente = evento(5);
        eventoExistente(existente);

        var ajuste = service.ajustarXpMetricaDia(USUARIO_ID, DIA_ID, 10);

        assertThat(existente.getQuantidade()).isEqualTo(10);
        assertThat(ajuste.xpAnterior()).isEqualTo(5);
        assertThat(usuario.getXpTotal()).isEqualTo(10);
    }

    @Test
    void naoDeveAlterarXpTotalQuandoXpDoDiaJaEstaNoTeto() {
        usuarioComXp(10);
        eventoExistente(evento(10));

        var ajuste = service.ajustarXpMetricaDia(USUARIO_ID, DIA_ID, 10);

        assertThat(ajuste.xpTotal()).isEqualTo(10);
        assertThat(usuario.getXpTotal()).isEqualTo(10);
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void deveDescerXpTotalAoDesfazer() {
        usuarioComXp(12);
        XpEvento existente = evento(10);
        eventoExistente(existente);

        service.ajustarXpMetricaDia(USUARIO_ID, DIA_ID, 3);

        assertThat(existente.getQuantidade()).isEqualTo(3);
        assertThat(usuario.getXpTotal()).isEqualTo(5);
    }

    @Test
    void deveRemoverEventoQuandoXpVoltaAZero() {
        usuarioComXp(4);
        XpEvento existente = evento(4);
        eventoExistente(existente);

        var ajuste = service.ajustarXpMetricaDia(USUARIO_ID, DIA_ID, 0);

        verify(xpEventoRepository).delete(existente);
        assertThat(ajuste.xpAtual()).isZero();
        assertThat(usuario.getXpTotal()).isZero();
    }

    @Test
    void deveFazerONivelDescerQuandoXpTotalCaiAbaixoDoLimite() {
        usuarioComXp(10);
        assertThat(usuario.getNivel()).isEqualTo(2);
        eventoExistente(evento(10));

        var ajuste = service.ajustarXpMetricaDia(USUARIO_ID, DIA_ID, 0);

        assertThat(usuario.getXpTotal()).isZero();
        assertThat(usuario.getNivel()).isEqualTo(1);
        assertThat(ajuste.progresso().nivel()).isEqualTo(1);
    }

    @Test
    void naoDeveDeixarXpTotalNegativo() {
        usuarioComXp(4);
        eventoExistente(evento(10));

        service.ajustarXpMetricaDia(USUARIO_ID, DIA_ID, 0);

        assertThat(usuario.getXpTotal()).isZero();
    }

    @Test
    void naoDeveCriarEventoNemMexerNoSaldoQuandoNaoHaEventoEXpEZero() {
        usuarioComXp(7);
        eventoExistente(null);

        service.ajustarXpMetricaDia(USUARIO_ID, DIA_ID, 0);

        verify(xpEventoRepository, never()).save(any());
        verify(xpEventoRepository, never()).delete(any());
        verify(usuarioRepository, never()).save(any());
        assertThat(usuario.getXpTotal()).isEqualTo(7);
    }

    @Test
    void deveLancarNoSuchElementQuandoUsuarioNaoExiste() {
        when(usuarioRepository.findByIdForUpdate(USUARIO_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.ajustarXpMetricaDia(USUARIO_ID, DIA_ID, 5))
                .isInstanceOf(NoSuchElementException.class);
        verify(xpEventoRepository, never()).save(any());
    }

    @Test
    void eventosDeBlocoETarefaContinuamImutaveis() {
        XpEvento bloco = new XpEvento(UUID.randomUUID(), USUARIO_ID, TipoXpEvento.BLOCO_CONCLUIDO, DIA_ID, 5, AGORA);
        XpEvento tarefa = new XpEvento(UUID.randomUUID(), USUARIO_ID, TipoXpEvento.TAREFA_FINALIZADA, DIA_ID, 5, AGORA);

        assertThatThrownBy(() -> bloco.atualizarQuantidade(9)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> tarefa.atualizarQuantidade(9)).isInstanceOf(IllegalStateException.class);
        assertThat(bloco.getQuantidade()).isEqualTo(5);
    }
}
