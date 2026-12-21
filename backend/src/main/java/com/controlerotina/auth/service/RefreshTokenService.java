package com.controlerotina.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.entity.OrigemSessao;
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
    private final Duration janelaReuso;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            SecurityProperties securityProperties,
            Clock clock,
            @Value("${app.security.refresh-reuse-window:10s}") Duration janelaReuso
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.securityProperties = securityProperties;
        this.clock = clock;
        this.janelaReuso = janelaReuso;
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

    @Transactional
    public String emitirAgente(UUID usuarioId, String rotulo) {
        Instant agora = clock.instant();
        String token = TokenOpaco.gerar();
        RefreshToken refreshToken = RefreshToken.paraAgente(
                UUID.randomUUID(),
                usuarioId,
                TokenOpaco.hash(token),
                agora.plus(securityProperties.jwt().ttlRefresh(true)),
                agora,
                rotulo,
                UUID.randomUUID()
        );
        refreshToken.registrarUso(agora);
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
            reagirAoReuso(atual, atual.getRevokedAt(), agora);
            throw new CredenciaisInvalidasException();
        }
        if (!atual.getExpiresAt().isAfter(agora)) {
            throw new CredenciaisInvalidasException();
        }
        // Gasta o token só se ainda ativo: 0 linhas = outro pedido (ou a revogação do agente) chegou antes.
        if (refreshTokenRepository.revogarSeAtivo(atual.getId(), agora) == 0) {
            reagirAoReuso(atual, refreshTokenRepository.revokedAtDe(atual.getId()), agora);
            throw new CredenciaisInvalidasException();
        }
        String novoToken = TokenOpaco.gerar();
        RefreshToken novo = atual.getOrigem() == OrigemSessao.MCP
                ? RefreshToken.paraAgente(UUID.randomUUID(), atual.getUsuarioId(), TokenOpaco.hash(novoToken),
                        agora.plus(securityProperties.jwt().ttlRefresh(true)), agora, atual.getRotulo(), atual.getAgenteId())
                : new RefreshToken(UUID.randomUUID(), atual.getUsuarioId(), TokenOpaco.hash(novoToken),
                        agora.plus(securityProperties.jwt().ttlRefresh(atual.isLembrar())), agora, atual.isLembrar());
        novo.registrarUso(agora);
        refreshTokenRepository.save(novo);
        limparTokensAntigos();
        return new Rotacao(atual.getUsuarioId(), novoToken, atual.isLembrar(), atual.getOrigem());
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

    @Transactional(readOnly = true)
    public List<RefreshToken> listarAgentes(UUID usuarioId) {
        return refreshTokenRepository.findAgentesAtivos(usuarioId, clock.instant());
    }

    /** Revoga o token ativo do agente; false se for de outro usuário, inexistente ou já revogado. */
    @Transactional
    public boolean revogarAgente(UUID usuarioId, UUID agenteId) {
        return revogarTokensDoAgente(usuarioId, agenteId, clock.instant()) > 0;
    }

    /**
     * Repete o UPDATE: sob READ COMMITTED, a 1ª instrução espera o lock da linha que uma rotação concorrente está
     * gastando e não enxerga o token novo que ela inseriu; a 2ª, já com snapshot novo, o revoga.
     */
    private int revogarTokensDoAgente(UUID usuarioId, UUID agenteId, Instant agora) {
        return refreshTokenRepository.revogarAgente(usuarioId, agenteId, agora)
                + refreshTokenRepository.revogarAgente(usuarioId, agenteId, agora);
    }

    /**
     * Reuso de web = possível roubo (derruba a família); de agente MCP derruba só aquele agente. Exceção: token gasto
     * por rotação há menos que a janela é a corrida de duas abas, não roubo (D13): 401 sem efeito colateral.
     */
    private void reagirAoReuso(RefreshToken atual, Instant revogadoEm, Instant agora) {
        if (revogadoEm != null && !revogadoEm.isBefore(agora.minus(janelaReuso))
                && refreshTokenRepository.existeSucessorDeRotacao(atual.getUsuarioId(), atual.getOrigem(), revogadoEm, atual.getId())) {
            return;
        }
        if (atual.getOrigem() == OrigemSessao.MCP) {
            revogarTokensDoAgente(atual.getUsuarioId(), atual.getAgenteId(), agora);
        } else {
            revogarFamilia(atual.getUsuarioId(), agora);
        }
    }

    private void revogarFamilia(UUID usuarioId, Instant agora) {
        for (RefreshToken token : refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(usuarioId)) {
            token.revogar(agora);
        }
    }

    public record Rotacao(UUID usuarioId, String novoToken, boolean lembrar, OrigemSessao origem) {

        public Rotacao(UUID usuarioId, String novoToken, boolean lembrar) {
            this(usuarioId, novoToken, lembrar, OrigemSessao.WEB);
        }
    }
}
