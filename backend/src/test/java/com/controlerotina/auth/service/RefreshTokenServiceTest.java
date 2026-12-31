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

    @Test
    void deveAceitarRefreshAtivo() {
        RefreshToken ativo = token(USUARIO_A, "ok", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("ok"))).thenReturn(Optional.of(ativo));

        assertThat(service.exigirAtivo("ok")).isSameAs(ativo);
    }

    @Test
    void deveRejeitarRefreshRevogadoOuExpiradoAoExigirAtivo() {
        RefreshToken revogado = token(USUARIO_A, "rev", AGORA.plus(Duration.ofDays(1)), AGORA.minusSeconds(5));
        RefreshToken expirado = token(USUARIO_A, "exp", AGORA.minusSeconds(1), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("rev"))).thenReturn(Optional.of(revogado));
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("exp"))).thenReturn(Optional.of(expirado));

        assertThatThrownBy(() -> service.exigirAtivo("rev")).isInstanceOf(CredenciaisInvalidasException.class);
        assertThatThrownBy(() -> service.exigirAtivo("exp")).isInstanceOf(CredenciaisInvalidasException.class);
    }

    @Test
    void cookieAusenteEmBrancoOuSemUsuarioNaoIdentificaSessao() {
        assertThat(service.sessaoAtualDoCookie(null, USUARIO_A)).isNull();
        assertThat(service.sessaoAtualDoCookie("  ", USUARIO_A)).isNull();
        assertThat(service.sessaoAtualDoCookie("cookie", null)).isNull();
        verify(refreshTokenRepository, never()).findByTokenHash(any());
    }

    @Test
    void cookieDeOutroUsuarioAgenteOuInativoNaoIdentificaSessao() {
        RefreshToken deOutro = token(USUARIO_B, "b", AGORA.plus(Duration.ofDays(1)), null);
        RefreshToken agente = RefreshToken.paraAgente(
                UUID.randomUUID(), USUARIO_A, TokenOpaco.hash("mcp"), AGORA.plus(Duration.ofDays(1)), AGORA, "Cursor",
                UUID.randomUUID());
        RefreshToken revogado = token(USUARIO_A, "off", AGORA.plus(Duration.ofDays(1)), AGORA.minusSeconds(1));
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("b"))).thenReturn(Optional.of(deOutro));
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("mcp"))).thenReturn(Optional.of(agente));
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("off"))).thenReturn(Optional.of(revogado));
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("sumido"))).thenReturn(Optional.empty());

        assertThat(service.sessaoAtualDoCookie("b", USUARIO_A)).isNull();
        assertThat(service.sessaoAtualDoCookie("mcp", USUARIO_A)).isNull();
        assertThat(service.sessaoAtualDoCookie("off", USUARIO_A)).isNull();
        assertThat(service.sessaoAtualDoCookie("sumido", USUARIO_A)).isNull();
    }

    @Test
    void cookieWebAtivoDoProprioUsuarioIdentificaSessao() {
        RefreshToken ativo = token(USUARIO_A, "web", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("web"))).thenReturn(Optional.of(ativo));

        assertThat(service.sessaoAtualDoCookie("web", USUARIO_A)).isSameAs(ativo);
    }

    @Test
    void rotacionarEmBrancoDeveRecusarSemConsultarRepositorio() {
        assertThatThrownBy(() -> service.rotacionar(null)).isInstanceOf(CredenciaisInvalidasException.class);
        assertThatThrownBy(() -> service.rotacionar(" ")).isInstanceOf(CredenciaisInvalidasException.class);
        verify(refreshTokenRepository, never()).findByTokenHash(any());
    }

    @Test
    void rotacaoDevePreservarInicioDaSessaoETrocarDispositivoQuandoInformado() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.deleteExpiradosOuRevogadosAntesDe(any())).thenReturn(0);
        RefreshToken atual = token(USUARIO_A, "sess", AGORA.plus(Duration.ofDays(1)), null);
        Instant inicio = AGORA.minus(Duration.ofDays(2));
        UUID sessaoId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
        atual.atribuirSessao(sessaoId, inicio, "Chrome no Windows");
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("sess"))).thenReturn(Optional.of(atual));

        service.rotacionar("sess", "App Android");

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getSessaoId()).isEqualTo(sessaoId);
        assertThat(captor.getValue().getSessaoIniciadaEm()).isEqualTo(inicio);
        assertThat(captor.getValue().getDispositivo()).isEqualTo("App Android");
    }

    @Test
    void logoutDeTokenDesconhecidoNaoDeveRevogarNada() {
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("nada"))).thenReturn(Optional.empty());

        service.revogar("nada");

        verify(refreshTokenRepository, never()).revogarSeAtivoComMotivo(any(), any(), any());
        verify(sessaoLock, never()).lock(any());
    }

    @Test
    void logoutDeTokenSemSessaoNaoDeveRevogarCadeia() {
        RefreshToken semSessao = token(USUARIO_A, "solto", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("solto"))).thenReturn(Optional.of(semSessao));
        org.mockito.Mockito.doAnswer(inv -> {
            limparSessao(semSessao);
            return null;
        }).when(refreshTokenRepository).flush();

        service.revogar("solto");

        verify(refreshTokenRepository).revogarSeAtivoComMotivo(
                semSessao.getId(), AGORA, com.controlerotina.auth.entity.MotivoRevogacao.LOGOUT);
        verify(refreshTokenRepository, never()).revogarCadeiaAtiva(any(), any(), any(), any());
    }

    @Test
    void revogarSessaoNulaDeveRetornarFalseSemTravar() {
        assertThat(service.revogarSessao(USUARIO_A, null)).isFalse();
        verify(sessaoLock, never()).lock(any());
        verify(refreshTokenRepository, never()).existsByUsuarioIdAndSessaoIdAndOrigem(any(), any(), any());
    }

    @Test
    void revogarSessaoInexistenteDeveRetornarFalse() {
        UUID sessao = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
        when(refreshTokenRepository.existsByUsuarioIdAndSessaoIdAndOrigem(
                USUARIO_A, sessao, com.controlerotina.auth.entity.OrigemSessao.WEB)).thenReturn(false);

        assertThat(service.revogarSessao(USUARIO_A, sessao)).isFalse();
        verify(refreshTokenRepository, never()).revogarSessao(any(), any(), any(), any());
    }

    @Test
    void listarSessoesDeveAtribuirIdQuandoTokenWebAindaNaoTemSessao() {
        RefreshToken semSessao = token(USUARIO_A, "legado", AGORA.plus(Duration.ofDays(1)), null);
        Instant inicio = AGORA.minusSeconds(90);
        semSessao.atribuirSessao(null, inicio, null);
        when(refreshTokenRepository.findSessoesWebAtivas(USUARIO_A, AGORA)).thenReturn(List.of(semSessao));

        assertThat(service.listarSessoesWeb(USUARIO_A)).containsExactly(semSessao);
        assertThat(semSessao.getSessaoId()).isNotNull();
        assertThat(semSessao.getSessaoIniciadaEm()).isEqualTo(inicio);
    }

    @Test
    void listarSessoesDeveUsarAgenteIdQuandoTokenMcpEstaSemSessao() {
        UUID agenteId = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
        RefreshToken mcp = RefreshToken.paraAgente(
                UUID.randomUUID(), USUARIO_A, TokenOpaco.hash("mcp"), AGORA.plus(Duration.ofDays(1)), AGORA, "Cursor",
                agenteId);
        limparSessao(mcp);
        RefreshToken mcpSemAgente = RefreshToken.paraAgente(
                UUID.randomUUID(), USUARIO_A, TokenOpaco.hash("mcp2"), AGORA.plus(Duration.ofDays(1)), AGORA, "Cursor",
                agenteId);
        limparSessao(mcpSemAgente);
        limparAgente(mcpSemAgente);
        when(refreshTokenRepository.findSessoesWebAtivas(USUARIO_A, AGORA)).thenReturn(List.of(mcp, mcpSemAgente));

        service.listarSessoesWeb(USUARIO_A);

        assertThat(mcp.getSessaoId()).isEqualTo(agenteId);
        assertThat(mcpSemAgente.getSessaoId()).isNotNull().isNotEqualTo(agenteId);
    }

    @Test
    void refreshDeTokenAnteriorDeSessaoRevogadaManualmenteNaoDeveDerrubarFamilia() {
        RefreshToken anterior = token(USUARIO_A, "ant", AGORA.plus(Duration.ofDays(1)), AGORA.minusSeconds(2));
        UUID sessaoId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
        anterior.atribuirSessao(sessaoId, AGORA.minusSeconds(30), "Chrome no Windows");
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("ant"))).thenReturn(Optional.of(anterior));
        when(refreshTokenRepository.existeRevogacaoManual(USUARIO_A, sessaoId)).thenReturn(true);

        assertThatThrownBy(() -> service.rotacionar("ant")).isInstanceOf(CredenciaisInvalidasException.class);

        verify(refreshTokenRepository, never()).findByUsuarioIdAndRevokedAtIsNull(any());
    }

    @Test
    void refreshRevogadoSemSessaoConhecidaDeveSeguirRegraDeReuso() {
        RefreshToken revogado = token(USUARIO_A, "orfao", AGORA.plus(Duration.ofDays(1)), AGORA.minusSeconds(30));
        RefreshToken irmao = token(USUARIO_A, "irmao", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findByTokenHash(TokenOpaco.hash("orfao"))).thenReturn(Optional.of(revogado));
        when(refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(USUARIO_A)).thenReturn(List.of(irmao));

        assertThatThrownBy(() -> service.rotacionar("orfao")).isInstanceOf(CredenciaisInvalidasException.class);

        assertThat(irmao.getRevokedAt()).isEqualTo(AGORA);
    }

    @Test
    void revogarOutrasDeveIgnorarSessaoAtualETokenSemId() {
        UUID atualId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
        UUID outraId = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
        RefreshToken atual = token(USUARIO_A, "atual", AGORA.plus(Duration.ofDays(1)), null);
        atual.atribuirSessao(atualId, AGORA, null);
        RefreshToken outra = token(USUARIO_A, "outra", AGORA.plus(Duration.ofDays(1)), null);
        outra.atribuirSessao(outraId, AGORA, null);
        RefreshToken semId = token(USUARIO_A, "sem", AGORA.plus(Duration.ofDays(1)), null);
        when(refreshTokenRepository.findSessoesWebAtivas(USUARIO_A, AGORA)).thenReturn(List.of(atual, outra, semId));
        when(refreshTokenRepository.existsByUsuarioIdAndSessaoIdAndOrigem(
                USUARIO_A, outraId, com.controlerotina.auth.entity.OrigemSessao.WEB)).thenReturn(true);
        org.mockito.Mockito.doAnswer(inv -> {
            limparSessao(semId);
            return null;
        }).when(refreshTokenRepository).flush();

        service.revogarOutrasSessoes(USUARIO_A, atualId);

        verify(refreshTokenRepository, org.mockito.Mockito.times(2)).revogarSessao(
                USUARIO_A, outraId, AGORA, com.controlerotina.auth.entity.MotivoRevogacao.MANUAL);
        verify(refreshTokenRepository, never()).revogarSessao(
                org.mockito.ArgumentMatchers.eq(USUARIO_A),
                org.mockito.ArgumentMatchers.eq(atualId),
                any(),
                any());
    }

    private static void limparSessao(RefreshToken token) {
        try {
            var campo = RefreshToken.class.getDeclaredField("sessaoId");
            campo.setAccessible(true);
            campo.set(token, null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void limparAgente(RefreshToken token) {
        try {
            var campo = RefreshToken.class.getDeclaredField("agenteId");
            campo.setAccessible(true);
            campo.set(token, null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
