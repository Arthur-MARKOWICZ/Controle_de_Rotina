package com.controlerotina.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.controlerotina.auth.jwt.JwtService;
import com.controlerotina.config.JwtSecretValidator;
import com.controlerotina.config.SecurityProperties;
import com.controlerotina.shared.exception.StateIntegracaoInvalidoException;

class IntegracaoStateServiceTest {

    private static final Instant AGORA = Instant.parse("2026-11-26T02:59:00Z");
    private static final UUID USUARIO = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OUTRO = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private final Relogio relogio = new Relogio();
    private SecurityProperties properties;
    private IntegracaoStateService service;

    @BeforeEach
    void setUp() {
        properties = new SecurityProperties(
                new SecurityProperties.Jwt("controle-rotina-test-secret-key-min-32-chars!",
                        Duration.ofMinutes(15), Duration.ofDays(5), Duration.ofDays(30), "controle-rotina", "controle-rotina-api"),
                new SecurityProperties.RefreshCookie("refresh_token", "/auth", true, false, "Lax"));
        service = new IntegracaoStateService(properties, relogio, new JwtSecretValidator(properties));
        relogio.agora = AGORA;
    }

    @Test
    void stateEmitidoDeveValerParaOMesmoUsuarioEProvedor() {
        String state = service.emitir("github", USUARIO);

        assertThatCode(() -> service.validar("github", USUARIO, state)).doesNotThrowAnyException();
    }

    @Test
    void deveValerAteOUltimoSegundoDoPrazo() {
        String state = service.emitir("github", USUARIO);
        relogio.agora = AGORA.plus(Duration.ofMinutes(9).plusSeconds(59));

        assertThatCode(() -> service.validar("github", USUARIO, state)).doesNotThrowAnyException();
    }

    @Test
    void reusarDentroDoPrazoDevePassarNasDuasVezes() {
        String state = service.emitir("github", USUARIO);

        assertThatCode(() -> {
            service.validar("github", USUARIO, state);
            service.validar("github", USUARIO, state);
        }).doesNotThrowAnyException();
    }

    @Test
    void doisStatesDoMesmoUsuarioDevemSerDiferentes() {
        assertThat(service.emitir("github", USUARIO)).isNotEqualTo(service.emitir("github", USUARIO));
    }

    @Test
    void deveRejeitarStateExpirado() {
        String state = service.emitir("github", USUARIO);
        relogio.agora = AGORA.plus(Duration.ofMinutes(10).plusSeconds(1));

        assertThatThrownBy(() -> service.validar("github", USUARIO, state))
                .isInstanceOf(StateIntegracaoInvalidoException.class);
    }

    @Test
    void deveRejeitarStateDeOutroUsuario() {
        String state = service.emitir("github", USUARIO);

        assertThatThrownBy(() -> service.validar("github", OUTRO, state))
                .isInstanceOf(StateIntegracaoInvalidoException.class);
    }

    @Test
    void deveRejeitarStateDeOutroProvedor() {
        String state = service.emitir("notion", USUARIO);

        assertThatThrownBy(() -> service.validar("github", USUARIO, state))
                .isInstanceOf(StateIntegracaoInvalidoException.class);
    }

    @Test
    void deveRejeitarStateAdulterado() {
        String state = service.emitir("github", USUARIO);
        String adulterado = state.substring(0, state.length() - 2) + (state.endsWith("A") ? "BB" : "AA");

        assertThatThrownBy(() -> service.validar("github", USUARIO, adulterado))
                .isInstanceOf(StateIntegracaoInvalidoException.class);
        assertThatThrownBy(() -> service.validar("github", USUARIO, "lixo"))
                .isInstanceOf(StateIntegracaoInvalidoException.class);
        assertThatThrownBy(() -> service.validar("github", USUARIO, " "))
                .isInstanceOf(StateIntegracaoInvalidoException.class);
    }

    @Test
    void accessTokenNaoDevePassarComoState() {
        JwtService jwtService = new JwtService(properties, relogio, new JwtSecretValidator(properties));
        String accessToken = jwtService.emitirAccessToken(USUARIO);

        assertThatThrownBy(() -> service.validar("github", USUARIO, accessToken))
                .isInstanceOf(StateIntegracaoInvalidoException.class);
    }

    @Test
    void stateNaoDevePassarComoAccessToken() {
        JwtService jwtService = new JwtService(properties, relogio, new JwtSecretValidator(properties));

        assertThat(jwtService.extrairClaims(service.emitir("github", USUARIO))).isEmpty();
    }

    static class Relogio extends Clock {
        Instant agora = AGORA;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(agora, zone);
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }
}
