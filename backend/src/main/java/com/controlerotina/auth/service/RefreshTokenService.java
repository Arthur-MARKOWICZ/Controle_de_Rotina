package com.controlerotina.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.entity.RefreshToken;
import com.controlerotina.auth.repository.RefreshTokenRepository;
import com.controlerotina.config.SecurityProperties;
import com.controlerotina.shared.exception.CredenciaisInvalidasException;

@Service
public class RefreshTokenService {

    static final Duration JANELA_RETENCAO = Duration.ofDays(7);

    private final RefreshTokenRepository refreshTokenRepository;
    private final SecurityProperties securityProperties;
    private final Clock clock;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            SecurityProperties securityProperties,
            Clock clock
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.securityProperties = securityProperties;
        this.clock = clock;
    }

    @Transactional
    public String emitir(UUID usuarioId, boolean lembrar) {
        Instant agora = clock.instant();
        String token = TokenOpaco.gerar();
        RefreshToken refreshToken = new RefreshToken(
                UUID.randomUUID(),
                usuarioId,
                TokenOpaco.hash(token),
                agora.plus(securityProperties.jwt().ttlRefresh(lembrar)),
                agora,
                lembrar
        );
        refreshTokenRepository.save(refreshToken);
        return token;
    }

    @Transactional(readOnly = true)
    public RefreshToken exigirAtivo(String tokenBruto) {
        if (tokenBruto == null || tokenBruto.isBlank()) {
            throw new CredenciaisInvalidasException();
        }

        RefreshToken token = refreshTokenRepository.findByTokenHash(TokenOpaco.hash(tokenBruto))
                .orElseThrow(CredenciaisInvalidasException::new);

        if (!token.isAtivo(clock.instant())) {
            throw new CredenciaisInvalidasException();
        }
        return token;
    }

    @Transactional
    public void revogar(String tokenBruto) {
        if (tokenBruto == null || tokenBruto.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(TokenOpaco.hash(tokenBruto))
                .ifPresent(token -> {
                    if (token.getRevokedAt() == null) {
                        token.revogar(clock.instant());
                    }
                });
    }

    @Transactional(noRollbackFor = CredenciaisInvalidasException.class)
    public Rotacao rotacionar(String tokenBruto) {
        if (tokenBruto == null || tokenBruto.isBlank()) {
            throw new CredenciaisInvalidasException();
        }

        RefreshToken atual = refreshTokenRepository.findByTokenHash(TokenOpaco.hash(tokenBruto))
                .orElseThrow(CredenciaisInvalidasException::new);

        Instant agora = clock.instant();
        if (atual.getRevokedAt() != null) {
            revogarFamilia(atual.getUsuarioId(), agora);
            throw new CredenciaisInvalidasException();
        }
        if (!atual.getExpiresAt().isAfter(agora)) {
            throw new CredenciaisInvalidasException();
        }

        atual.revogar(agora);
        String novoToken = emitir(atual.getUsuarioId(), atual.isLembrar());
        limparTokensAntigos();
        return new Rotacao(atual.getUsuarioId(), novoToken, atual.isLembrar());
    }

    @Transactional
    public int limparTokensAntigos() {
        Instant limite = clock.instant().minus(JANELA_RETENCAO);
        return refreshTokenRepository.deleteExpiradosOuRevogadosAntesDe(limite);
    }

    /** Revoga todos os refresh tokens ativos do usuário (redefinição e troca de senha). */
    @Transactional
    public void revogarTodos(UUID usuarioId) {
        revogarFamilia(usuarioId, clock.instant());
    }

    private void revogarFamilia(UUID usuarioId, Instant agora) {
        for (RefreshToken token : refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(usuarioId)) {
            token.revogar(agora);
        }
    }

    public record Rotacao(UUID usuarioId, String novoToken, boolean lembrar) {
    }
}
