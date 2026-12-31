package com.controlerotina.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.controlerotina.auth.entity.SenhaRedefinicaoToken;
import com.controlerotina.auth.repository.SenhaRedefinicaoTokenRepository;
import com.controlerotina.calendario.service.IcalFeedService;
import com.controlerotina.shared.exception.TokenRedefinicaoInvalidoException;
import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class SenhaRedefinicaoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-10-29T10:00:00Z");
    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Mock
    private IcalFeedService icalFeedService;
    @Mock
    SenhaRedefinicaoTokenRepository tokenRepository;
    @Mock
    UsuarioRepository usuarioRepository;
    @Mock
    RefreshTokenService refreshTokenService;
    @Mock
    PasswordEncoder passwordEncoder;

    private final List<Object> eventos = new ArrayList<>();
    private Usuario ana;

    private SenhaRedefinicaoService servico(Instant instante) {
        return new SenhaRedefinicaoService(tokenRepository, usuarioRepository, refreshTokenService, icalFeedService,
                passwordEncoder, eventos::add, Clock.fixed(instante, ZoneOffset.UTC));
    }

    @BeforeEach
    void setUp() {
        ana = new Usuario(USUARIO, "ana@x.com", "hash-antigo", "Ana", AGORA, AGORA);
    }

    // ---- solicitar

    @Test
    void solicitarDeveGravarSoOHashPublicarEventoEInvalidarPendentes() {
        when(usuarioRepository.findByEmailForUpdate("ana@x.com")).thenReturn(Optional.of(ana));
        when(tokenRepository.findFirstByUsuarioIdOrderByCreatedAtDesc(USUARIO)).thenReturn(Optional.empty());

        servico(AGORA).solicitar("ana@x.com");

        ArgumentCaptor<SenhaRedefinicaoToken> salvo = ArgumentCaptor.forClass(SenhaRedefinicaoToken.class);
        verify(tokenRepository).invalidarPendentes(USUARIO, AGORA);
        verify(tokenRepository).save(salvo.capture());
        SenhaRedefinicaoSolicitadaEvent evento = (SenhaRedefinicaoSolicitadaEvent) eventos.get(0);
        assertThat(salvo.getValue().getTokenHash()).isEqualTo(TokenOpaco.hash(evento.token()))
                .isNotEqualTo(evento.token());
        assertThat(salvo.getValue().getExpiresAt()).isEqualTo(AGORA.plus(Duration.ofMinutes(30)));
        assertThat(evento.email()).isEqualTo("ana@x.com");
        assertThat(evento.nome()).isEqualTo("Ana");
    }

    @Test
    void solicitarDeveNormalizarMaiusculasEEspacos() {
        when(usuarioRepository.findByEmailForUpdate("ana@x.com")).thenReturn(Optional.of(ana));
        when(tokenRepository.findFirstByUsuarioIdOrderByCreatedAtDesc(USUARIO)).thenReturn(Optional.empty());

        servico(AGORA).solicitar("  Ana@X.com ");

        assertThat(eventos).hasSize(1);
    }

    @Test
    void solicitarComContaInexistenteNaoDeveCriarTokenNemEvento() {
        when(usuarioRepository.findByEmailForUpdate("x@x.com")).thenReturn(Optional.empty());

        servico(AGORA).solicitar("x@x.com");

        verify(tokenRepository, never()).save(any());
        verify(tokenRepository, never()).invalidarPendentes(any(), any());
        assertThat(eventos).isEmpty();
    }

    @Test
    void solicitarDentroDe60sNaoDeveCriarNovoTokenNemEvento() {
        when(usuarioRepository.findByEmailForUpdate("ana@x.com")).thenReturn(Optional.of(ana));
        when(tokenRepository.findFirstByUsuarioIdOrderByCreatedAtDesc(USUARIO))
                .thenReturn(Optional.of(tokenCriadoEm(AGORA)));

        servico(AGORA.plusSeconds(10)).solicitar("ana@x.com");

        verify(tokenRepository, never()).save(any());
        verify(tokenRepository, never()).invalidarPendentes(any(), any());
        assertThat(eventos).isEmpty();
    }

    @Test
    void solicitarAos59sAindaDeveBloquearEAos60sDeveLiberar() {
        when(usuarioRepository.findByEmailForUpdate("ana@x.com")).thenReturn(Optional.of(ana));
        when(tokenRepository.findFirstByUsuarioIdOrderByCreatedAtDesc(USUARIO))
                .thenReturn(Optional.of(tokenCriadoEm(AGORA)));

        servico(AGORA.plusSeconds(59)).solicitar("ana@x.com");
        assertThat(eventos).isEmpty();

        servico(AGORA.plusSeconds(60)).solicitar("ana@x.com");
        assertThat(eventos).hasSize(1);
    }

    @Test
    void solicitarApos61sDeveInvalidarOAnteriorEEnviarNovo() {
        when(usuarioRepository.findByEmailForUpdate("ana@x.com")).thenReturn(Optional.of(ana));
        when(tokenRepository.findFirstByUsuarioIdOrderByCreatedAtDesc(USUARIO))
                .thenReturn(Optional.of(tokenCriadoEm(AGORA)));
        Instant depois = AGORA.plusSeconds(61);

        servico(depois).solicitar("ana@x.com");

        verify(tokenRepository).invalidarPendentes(USUARIO, depois);
        assertThat(eventos).hasSize(1);
    }

    // ---- redefinir

    @Test
    void redefinirDeveTrocarSenhaRevogarSessoesEMarcarTokenUsado() {
        SenhaRedefinicaoToken token = tokenCriadoEm(AGORA);
        when(tokenRepository.consumir(TokenOpaco.hash("tok"), AGORA)).thenReturn(1);
        when(tokenRepository.findByTokenHash(TokenOpaco.hash("tok"))).thenReturn(Optional.of(token));
        when(usuarioRepository.findByIdForUpdate(USUARIO)).thenReturn(Optional.of(ana));
        when(passwordEncoder.encode("Nova@1234")).thenReturn("hash-novo");

        servico(AGORA).redefinir("tok", "Nova@1234");

        assertThat(ana.getSenhaHash()).isEqualTo("hash-novo");
        assertThat(ana.getUpdatedAt()).isEqualTo(AGORA);
        verify(refreshTokenService).revogarTodos(USUARIO);
        verify(icalFeedService).desativar(USUARIO);
        assertThat(ana.isEmailVerificado()).isTrue();
    }

    @Test
    void redefinirComTokenNaoConsumivelDeveLancar400SemTrocarSenha() {
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(tokenCriadoEm(AGORA)));
        when(usuarioRepository.findByIdForUpdate(USUARIO)).thenReturn(Optional.of(ana));
        when(tokenRepository.consumir(anyString(), any())).thenReturn(0);

        assertThatThrownBy(() -> servico(AGORA).redefinir("expirado-usado-ou-inexistente", "Nova@1234"))
                .isInstanceOfSatisfying(TokenRedefinicaoInvalidoException.class, ex -> {
                    assertThat(ex.getStatusCode().value()).isEqualTo(400);
                    assertThat(ex.getBody().getTitle()).isEqualTo("Link inválido ou expirado");
                });
        assertThat(ana.getSenhaHash()).isEqualTo("hash-antigo");
        assertThat(ana.isEmailVerificado()).isFalse();
        verify(refreshTokenService, never()).revogarTodos(any());
        verify(icalFeedService, never()).desativar(any());
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void redefinirComUsuarioSumidoDeveLancarOMesmoErro() {
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(tokenCriadoEm(AGORA)));
        when(usuarioRepository.findByIdForUpdate(USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servico(AGORA).redefinir("tok", "Nova@1234"))
                .isInstanceOf(TokenRedefinicaoInvalidoException.class);
        verify(refreshTokenService, never()).revogarTodos(any());
        verify(icalFeedService, never()).desativar(any());
    }

    @Test
    void redefinirDeveConsumirComOInstanteDoClockParaTratarOLimiteDeExpiracao() {
        Instant limite = AGORA.plus(Duration.ofMinutes(30));
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(tokenCriadoEm(AGORA)));
        when(usuarioRepository.findByIdForUpdate(USUARIO)).thenReturn(Optional.of(ana));
        when(tokenRepository.consumir(anyString(), any())).thenReturn(0);

        assertThatThrownBy(() -> servico(limite).redefinir("tok", "Nova@1234"))
                .isInstanceOf(TokenRedefinicaoInvalidoException.class);

        verify(tokenRepository).consumir(TokenOpaco.hash("tok"), limite);
    }

    @Test
    void redefinirDeveTravarOUsuarioAntesDeConsumirOToken() {
        when(tokenRepository.findByTokenHash(TokenOpaco.hash("tok"))).thenReturn(Optional.of(tokenCriadoEm(AGORA)));
        when(usuarioRepository.findByIdForUpdate(USUARIO)).thenReturn(Optional.of(ana));
        when(tokenRepository.consumir(TokenOpaco.hash("tok"), AGORA)).thenReturn(1);

        servico(AGORA).redefinir("tok", "Nova@1234");

        InOrder ordem = inOrder(usuarioRepository, tokenRepository);
        ordem.verify(usuarioRepository).findByIdForUpdate(USUARIO);
        ordem.verify(tokenRepository).consumir(TokenOpaco.hash("tok"), AGORA);
    }

    // ---- limpeza

    @Test
    void limparAntigosDeveUsarJanelaDe7Dias() {
        when(tokenRepository.deleteVencidosOuUsadosAntesDe(AGORA.minus(Duration.ofDays(7)))).thenReturn(5);

        assertThat(servico(AGORA).limparAntigos()).isEqualTo(5);
    }

    private static SenhaRedefinicaoToken tokenCriadoEm(Instant criadoEm) {
        return new SenhaRedefinicaoToken(UUID.randomUUID(), USUARIO, "h", criadoEm.plus(Duration.ofMinutes(30)), criadoEm);
    }
}
