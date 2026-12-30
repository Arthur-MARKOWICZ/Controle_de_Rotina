package com.controlerotina.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.auth.entity.RefreshToken;
import com.controlerotina.auth.repository.RefreshTokenRepository;
import com.controlerotina.config.SecurityProperties;
import com.controlerotina.shared.exception.CredenciaisInvalidasException;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant AGORA = Instant.parse("2026-10-29T12:00:00Z");
    private static final UUID USUARIO_A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID USUARIO_B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    @Mock
    RefreshTokenRepository refreshTokenRepository;

    @Mock
    SessaoLock sessaoLock;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        SecurityProperties properties = new SecurityProperties(
                new SecurityProperties.Jwt(
                        "controle-rotina-test-secret-key-min-32-chars!",
                        Duration.ofMinutes(15),
                        Duration.ofDays(5),
                        Duration.ofDays(30),
                        "controle-rotina",
                        "controle-rotina-api"
                ),
                new SecurityProperties.RefreshCookie("refresh_token", "/auth", true, false, "Lax")
        );
        service = new RefreshTokenService(
                refreshTokenRepository,
                properties,
                Clock.fixed(AGORA, ZoneOffset.UTC),
                Duration.ofSeconds(10),
                sessaoLock
        );
        // rotação gasta o token com UPDATE condicional; 1 = ainda estava ativo
        lenient().when(refreshTokenRepository.revogarSeAtivo(any(), any())).thenReturn(1);
    }

    @Test
    void rotacaoPerdidaParaOutroPedidoDeveRevogarFamiliaWebENaoEmitirNovo() {
        RefreshToken atual = token(USUARIO_A, "t", AGORA.plus(Duration.ofDays(1)), null);
        RefreshToken irmao = token(USUARIO_A, "i", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("t"))).thenReturn(Optional.of(atual));
        when(refreshTokenRepository.revogarSeAtivo(atual.getId(), AGORA)).thenReturn(0);
        when(refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(USUARIO_A)).thenReturn(List.of(irmao));

        assertThatThrownBy(() -> service.rotacionar("t")).isInstanceOf(CredenciaisInvalidasException.class);

        assertThat(irmao.getRevokedAt()).isEqualTo(AGORA);
        verify(refreshTokenRepository, never()).save(any());
    }

    private RefreshToken revogadoHa(long segundos, boolean porRotacao) {
        RefreshToken revogado = token(USUARIO_A, "r", AGORA.plus(Duration.ofDays(1)), AGORA.minusSeconds(segundos));
        lenient().when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("r"))).thenReturn(Optional.of(revogado));
        lenient().when(refreshTokenRepository.existeSucessorDeRotacao(USUARIO_A, OrigemSessao.WEB,
                AGORA.minusSeconds(segundos), revogado.getId())).thenReturn(porRotacao);
        return revogado;
    }

    @Test
    void reusoDentroDaJanelaDeRotacaoDeveDar401SemRevogarAFamilia() {
        revogadoHa(5, true);

        assertThatThrownBy(() -> service.rotacionar("r")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(refreshTokenRepository, never()).findByUsuarioIdAndRevokedAtIsNull(any());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void reusoExatamenteNoLimiteDaJanelaAindaDeveSerTolerado() {
        revogadoHa(10, true);

        assertThatThrownBy(() -> service.rotacionar("r")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(refreshTokenRepository, never()).findByUsuarioIdAndRevokedAtIsNull(any());
    }

    @Test
    void reusoForaDaJanelaDeveRevogarAFamiliaMesmoComSucessor() {
        revogadoHa(11, true);
        RefreshToken irmao = token(USUARIO_A, "i", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(USUARIO_A)).thenReturn(List.of(irmao));

        assertThatThrownBy(() -> service.rotacionar("r")).isInstanceOf(CredenciaisInvalidasException.class);

        assertThat(irmao.getRevokedAt()).isEqualTo(AGORA);
    }

    @Test
    void reusoDeTokenRevogadoPorLogoutDentroDaJanelaDeveRevogarAFamilia() {
        revogadoHa(1, false);
        RefreshToken irmao = token(USUARIO_A, "i", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(USUARIO_A)).thenReturn(List.of(irmao));

        assertThatThrownBy(() -> service.rotacionar("r")).isInstanceOf(CredenciaisInvalidasException.class);

        assertThat(irmao.getRevokedAt()).isEqualTo(AGORA);
    }

    @Test
    void corridaPerdidaParaRotacaoRecenteDeveDar401SemRevogarAFamilia() {
        RefreshToken atual = token(USUARIO_A, "t", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("t"))).thenReturn(Optional.of(atual));
        when(refreshTokenRepository.revogarSeAtivo(atual.getId(), AGORA)).thenReturn(0);
        when(refreshTokenRepository.revokedAtDe(atual.getId())).thenReturn(AGORA.minusMillis(30));
        when(refreshTokenRepository.existeSucessorDeRotacao(USUARIO_A, OrigemSessao.WEB, AGORA.minusMillis(30), atual.getId()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.rotacionar("t")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(refreshTokenRepository, never()).findByUsuarioIdAndRevokedAtIsNull(any());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rotacaoDeSessaoWebDeveDevolverOrigemWeb() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("w")))
                .thenReturn(Optional.of(token(USUARIO_A, "w", AGORA.plus(Duration.ofDays(1)), null)));

        assertThat(service.rotacionar("w").origem()).isEqualTo(com.controlerotina.auth.entity.OrigemSessao.WEB);
    }

    @Test
    void deveEmitirTokenOpacoEPersistirHash() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        String token = service.emitir(USUARIO_A, false);

        assertThat(token).isNotBlank();
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        RefreshToken salvo = captor.getValue();
        assertThat(salvo.getUsuarioId()).isEqualTo(USUARIO_A);
        assertThat(salvo.getTokenHash()).isEqualTo(TokenOpaco.hash(token));
        assertThat(salvo.getExpiresAt()).isEqualTo(AGORA.plus(Duration.ofDays(5)));
        assertThat(salvo.getRevokedAt()).isNull();
    }

    @Test
    void deveEmitirTokenDe30DiasQuandoLembrar() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        service.emitir(USUARIO_A, true);

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getExpiresAt()).isEqualTo(AGORA.plus(Duration.ofDays(30)));
        assertThat(captor.getValue().isLembrar()).isTrue();
    }

    @Test
    void rotacaoDeveManterTtlDe30DiasEmVariasRotacoes() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.deleteExpiradosOuRevogadosAntesDe(any())).thenReturn(0);
        RefreshToken atual = token(USUARIO_A, "t0", AGORA.plus(Duration.ofDays(3)), null, true);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("t0"))).thenReturn(Optional.of(atual));

        RefreshTokenService.Rotacao r1 = service.rotacionar("t0");
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        RefreshToken novo = captor.getValue();
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash(r1.novoToken()))).thenReturn(Optional.of(novo));
        RefreshTokenService.Rotacao r2 = service.rotacionar(r1.novoToken());

        assertThat(r1.lembrar()).isTrue();
        assertThat(r2.lembrar()).isTrue();
        assertThat(novo.getExpiresAt()).isEqualTo(AGORA.plus(Duration.ofDays(30)));
        verify(refreshTokenRepository, org.mockito.Mockito.times(2)).save(captor.capture());
        assertThat(captor.getValue().getExpiresAt()).isEqualTo(AGORA.plus(Duration.ofDays(30)));
    }

    @Test
    void rotacaoDeTokenNaoLembradoDeveManter5Dias() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.deleteExpiradosOuRevogadosAntesDe(any())).thenReturn(0);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("t0")))
                .thenReturn(Optional.of(token(USUARIO_A, "t0", AGORA.plus(Duration.ofDays(3)), null)));

        RefreshTokenService.Rotacao rotacao = service.rotacionar("t0");

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        assertThat(rotacao.lembrar()).isFalse();
        assertThat(captor.getValue().getExpiresAt()).isEqualTo(AGORA.plus(Duration.ofDays(5)));
    }

    @Test
    void reusoDeTokenLembradoRevogadoDeveRevogarFamiliaSemEmitirNovo() {
        RefreshToken revogado = token(USUARIO_A, "r", AGORA.plus(Duration.ofDays(20)), AGORA.minusSeconds(5), true);
        RefreshToken irmao = token(USUARIO_A, "i", AGORA.plus(Duration.ofDays(20)), null, true);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("r"))).thenReturn(Optional.of(revogado));
        when(refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(USUARIO_A)).thenReturn(List.of(irmao));

        assertThatThrownBy(() -> service.rotacionar("r")).isInstanceOf(CredenciaisInvalidasException.class);

        assertThat(irmao.getRevokedAt()).isEqualTo(AGORA);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void deveRejeitarTokenLembradoExpirado() {
        RefreshToken expirado = token(USUARIO_A, "e", AGORA.minusSeconds(1), null, true);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("e"))).thenReturn(Optional.of(expirado));

        assertThatThrownBy(() -> service.rotacionar("e")).isInstanceOf(CredenciaisInvalidasException.class);

        assertThat(expirado.getRevokedAt()).isNull();
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void deveRejeitarRefreshEmBranco() {
        assertThatThrownBy(() -> service.exigirAtivo("  "))
                .isInstanceOf(CredenciaisInvalidasException.class);
        assertThatThrownBy(() -> service.exigirAtivo(null))
                .isInstanceOf(CredenciaisInvalidasException.class);
        verify(refreshTokenRepository, never()).findByTokenHash(any());
    }

    @Test
    void deveRejeitarRefreshDesconhecido() {
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("sumido")))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.exigirAtivo("sumido"))
                .isInstanceOf(CredenciaisInvalidasException.class);
    }

    @Test
    void deveRejeitarRefreshExpiradoSemRotacionar() {
        RefreshToken expirado = token(USUARIO_A, "velho", AGORA.minusSeconds(1), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("velho")))
                .thenReturn(Optional.of(expirado));

        assertThatThrownBy(() -> service.rotacionar("velho"))
                .isInstanceOf(CredenciaisInvalidasException.class);
        assertThat(expirado.getRevokedAt()).isNull();
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void reusoDeRefreshRevogadoDeveRevogarFamiliaDoUsuario() {
        RefreshToken revogado = token(USUARIO_A, "reusado", AGORA.plus(Duration.ofDays(1)), AGORA.minusSeconds(10));
        RefreshToken irmaoAtivo = token(USUARIO_A, "irmao", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("reusado")))
                .thenReturn(Optional.of(revogado));
        when(refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(USUARIO_A))
                .thenReturn(List.of(irmaoAtivo));

        assertThatThrownBy(() -> service.rotacionar("reusado"))
                .isInstanceOf(CredenciaisInvalidasException.class);

        assertThat(irmaoAtivo.getRevokedAt()).isEqualTo(AGORA);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rotacionarTokenDeOutroUsuarioNaoDeveAlterarFamiliaDoUsuarioA() {
        RefreshToken tokenB = token(USUARIO_B, "do-b", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("do-b")))
                .thenReturn(Optional.of(tokenB));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.deleteExpiradosOuRevogadosAntesDe(any())).thenReturn(0);

        RefreshTokenService.Rotacao rotacao = service.rotacionar("do-b");

        assertThat(rotacao.usuarioId()).isEqualTo(USUARIO_B);
        verify(refreshTokenRepository).revogarSeAtivo(tokenB.getId(), AGORA);
        verify(refreshTokenRepository, never()).findByUsuarioIdAndRevokedAtIsNull(USUARIO_A);
    }

    @Test
    void revogarTokenAusenteOuEmBrancoNaoDeveTocarNoRepositorio() {
        service.revogar(null);
        service.revogar("  ");

        verify(refreshTokenRepository, never()).findByTokenHash(any());
    }

    @Test
    void logoutNaoDeveSobrescreverMotivoDeTokenJaRevogado() {
        RefreshToken revogado = token(USUARIO_A, "r", AGORA.plus(Duration.ofDays(1)), AGORA.minusSeconds(5));
        revogado.revogar(AGORA.minusSeconds(5), com.controlerotina.auth.entity.MotivoRevogacao.ROTACAO);
        UUID sessaoId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
        revogado.atribuirSessao(sessaoId, AGORA.minusSeconds(30), "Chrome no Windows");
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("r"))).thenReturn(Optional.of(revogado));

        service.revogar("r");

        assertThat(revogado.getMotivoRevogacao()).isEqualTo(com.controlerotina.auth.entity.MotivoRevogacao.ROTACAO);
        verify(refreshTokenRepository).revogarSeAtivoComMotivo(
                revogado.getId(), AGORA, com.controlerotina.auth.entity.MotivoRevogacao.LOGOUT);
        verify(refreshTokenRepository, org.mockito.Mockito.atLeastOnce()).revogarCadeiaAtiva(
                USUARIO_A, sessaoId, AGORA, com.controlerotina.auth.entity.MotivoRevogacao.LOGOUT);
    }

    @Test
    void limparTokensAntigosComListaVaziaDeveRetornarZero() {
        when(refreshTokenRepository.deleteExpiradosOuRevogadosAntesDe(AGORA.minus(RefreshTokenService.JANELA_RETENCAO)))
                .thenReturn(0);

        assertThat(service.limparTokensAntigos()).isZero();
    }

    @Test
    void limparTokensAntigosDeveDelegarLimiteDeRetencao() {
        when(refreshTokenRepository.deleteExpiradosOuRevogadosAntesDe(AGORA.minus(RefreshTokenService.JANELA_RETENCAO)))
                .thenReturn(3);

        assertThat(service.limparTokensAntigos()).isEqualTo(3);
    }

    private static RefreshToken token(UUID usuarioId, String bruto, Instant expiresAt, Instant revokedAt) {
        return token(usuarioId, bruto, expiresAt, revokedAt, false);
    }

    private static RefreshToken token(UUID usuarioId, String bruto, Instant expiresAt, Instant revokedAt, boolean lembrar) {
        RefreshToken token = new RefreshToken(
                UUID.randomUUID(),
                usuarioId,
                TokenOpaco.hash(bruto),
                expiresAt,
                AGORA.minus(Duration.ofDays(1)),
                lembrar
        );
        if (revokedAt != null) {
            token.revogar(revokedAt);
        }
        return token;
    }

    @Test
    void revogarTodosDeveRevogarSoOsAtivosDoUsuario() {
        RefreshToken a = new RefreshToken(UUID.randomUUID(), USUARIO_A, "ha", AGORA.plusSeconds(60), AGORA, false);
        RefreshToken b = new RefreshToken(UUID.randomUUID(), USUARIO_A, "hb", AGORA.plusSeconds(60), AGORA, true);
        when(refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(USUARIO_A)).thenReturn(List.of(a, b));

        service.revogarTodos(USUARIO_A);

        assertThat(a.getRevokedAt()).isEqualTo(AGORA);
        assertThat(b.getRevokedAt()).isEqualTo(AGORA);
        verify(refreshTokenRepository, never()).findByUsuarioIdAndRevokedAtIsNull(USUARIO_B);
    }

    @Test
    void refreshDeSessaoRevogadaComoManualNaoDeveRevogarFamilia() {
        RefreshToken revogado = token(USUARIO_A, "m", AGORA.plus(Duration.ofDays(1)), AGORA.minusSeconds(1));
        revogado.revogar(AGORA.minusSeconds(1), com.controlerotina.auth.entity.MotivoRevogacao.MANUAL);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("m"))).thenReturn(Optional.of(revogado));

        assertThatThrownBy(() -> service.rotacionar("m")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(refreshTokenRepository, never()).findByUsuarioIdAndRevokedAtIsNull(any());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void revogarTodosSemTokensAtivosNaoDeveFalhar() {
        when(refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(USUARIO_A)).thenReturn(List.of());

        service.revogarTodos(USUARIO_A);

        verify(refreshTokenRepository).findByUsuarioIdAndRevokedAtIsNull(USUARIO_A);
    }
}
