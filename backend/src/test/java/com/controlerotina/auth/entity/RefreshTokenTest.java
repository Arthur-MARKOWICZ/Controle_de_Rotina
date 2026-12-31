package com.controlerotina.auth.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class RefreshTokenTest {

    private static final Instant AGORA = Instant.parse("2026-12-30T12:00:00Z");
    private static final UUID USUARIO = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Test
    void deveAtualizarDispositivoQuandoTextoVeioPreenchido() {
        RefreshToken token = token();

        token.atualizarDispositivo("Chrome no Windows");

        assertThat(token.getDispositivo()).isEqualTo("Chrome no Windows");
    }

    @Test
    void naoDeveApagarDispositivoQuandoTextoNulo() {
        RefreshToken token = token();
        token.atualizarDispositivo("App Android");

        token.atualizarDispositivo(null);

        assertThat(token.getDispositivo()).isEqualTo("App Android");
    }

    @Test
    void naoDeveApagarDispositivoQuandoTextoEmBranco() {
        RefreshToken token = token();
        token.atualizarDispositivo("App Android");

        token.atualizarDispositivo("   ");

        assertThat(token.getDispositivo()).isEqualTo("App Android");
    }

    @Test
    void deveEstarAtivoQuandoNaoRevogadoEAindaNaoExpirou() {
        assertThat(token().isAtivo(AGORA)).isTrue();
    }

    @Test
    void naoDeveEstarAtivoQuandoRevogado() {
        RefreshToken token = token();
        token.revogar(AGORA, MotivoRevogacao.LOGOUT);

        assertThat(token.isAtivo(AGORA)).isFalse();
        assertThat(token.getMotivoRevogacao()).isEqualTo(MotivoRevogacao.LOGOUT);
    }

    @Test
    void naoDeveEstarAtivoNoInstanteDaExpiracao() {
        RefreshToken token = new RefreshToken(
                UUID.randomUUID(), USUARIO, "hash", AGORA, AGORA.minusSeconds(60), false);

        assertThat(token.isAtivo(AGORA)).isFalse();
    }

    @Test
    void atribuirSessaoNaoDeveApagarDispositivoQuandoNovoValorENulo() {
        RefreshToken token = token();
        token.atribuirSessao(UUID.randomUUID(), AGORA, "Chrome no Windows");

        token.atribuirSessao(token.getSessaoId(), AGORA, null);

        assertThat(token.getDispositivo()).isEqualTo("Chrome no Windows");
    }

    @Test
    void revogarSemMotivoNaoDeveInventarMotivo() {
        RefreshToken token = token();

        token.revogar(AGORA);

        assertThat(token.getRevokedAt()).isEqualTo(AGORA);
        assertThat(token.getMotivoRevogacao()).isNull();
    }

    private static RefreshToken token() {
        return new RefreshToken(UUID.randomUUID(), USUARIO, "hash", AGORA.plusSeconds(3600), AGORA, false);
    }
}
