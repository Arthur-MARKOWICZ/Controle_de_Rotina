package com.controlerotina.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.entity.MotivoRevogacao;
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
    private final SessaoLock sessaoLock;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            SecurityProperties securityProperties,
            Clock clock,
            @Value("${app.security.refresh-reuse-window:10s}") Duration janelaReuso,
            SessaoLock sessaoLock
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.securityProperties = securityProperties;
        this.clock = clock;
        this.janelaReuso = janelaReuso;
        this.sessaoLock = sessaoLock;
    }

    @Transactional
    public String emitir(UUID usuarioId, boolean lembrar) {
        return emitir(usuarioId, lembrar, null);
    }

    @Transactional
    public String emitir(UUID usuarioId, boolean lembrar, String dispositivo) {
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
        refreshToken.atribuirSessao(UUID.randomUUID(), agora, dispositivo);
        refreshToken.registrarUso(agora);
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

    /**
     * Identifica a sessão do cookie sem disparar detecção de reuso. Token inexistente, de outro usuário
     * ou já inativo → {@code null}.
     */
    @Transactional(readOnly = true)
    public RefreshToken sessaoAtualDoCookie(String tokenBruto, UUID usuarioId) {
        if (tokenBruto == null || tokenBruto.isBlank() || usuarioId == null) {
            return null;
        }
        return refreshTokenRepository.findByTokenHash(TokenOpaco.hash(tokenBruto))
                .filter(token -> usuarioId.equals(token.getUsuarioId()))
                .filter(token -> token.getOrigem() == OrigemSessao.WEB)
                .filter(token -> token.isAtivo(clock.instant()))
                .orElse(null);
    }

    @Transactional
    public void revogar(String tokenBruto) {
        if (tokenBruto == null || tokenBruto.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(TokenOpaco.hash(tokenBruto))
                .ifPresent(token -> {
                    garantirSessao(token);
                    refreshTokenRepository.flush();
                    UUID sessaoId = token.getSessaoId();
                    sessaoLock.lock(sessaoId);
                    Instant agora = clock.instant();
                    refreshTokenRepository.revogarSeAtivoComMotivo(token.getId(), agora, MotivoRevogacao.LOGOUT);
                    if (sessaoId != null) {
                        refreshTokenRepository.revogarCadeiaAtiva(
                                token.getUsuarioId(), sessaoId, agora, MotivoRevogacao.LOGOUT);
                        refreshTokenRepository.revogarCadeiaAtiva(
                                token.getUsuarioId(), sessaoId, agora, MotivoRevogacao.LOGOUT);
                    }
                });
    }

    @Transactional(noRollbackFor = CredenciaisInvalidasException.class)
    public Rotacao rotacionar(String tokenBruto) {
        return rotacionar(tokenBruto, null);
    }

    @Transactional(noRollbackFor = CredenciaisInvalidasException.class)
    public Rotacao rotacionar(String tokenBruto, String dispositivo) {
        if (tokenBruto == null || tokenBruto.isBlank()) {
            throw new CredenciaisInvalidasException();
        }

        RefreshToken atual = refreshTokenRepository.findByTokenHash(TokenOpaco.hash(tokenBruto))
                .orElseThrow(CredenciaisInvalidasException::new);

        garantirSessao(atual);
        sessaoLock.lock(atual.getSessaoId());

        Instant agora = clock.instant();
        if (atual.getRevokedAt() != null) {
            recusarSeManualOuReuso(atual, atual.getRevokedAt(), atual.getMotivoRevogacao(), agora);
            throw new CredenciaisInvalidasException();
        }
        if (!atual.getExpiresAt().isAfter(agora)) {
            throw new CredenciaisInvalidasException();
        }
        // Gasta o token só se ainda ativo: 0 linhas = outro pedido (ou a revogação do agente) chegou antes.
        if (refreshTokenRepository.revogarSeAtivo(atual.getId(), agora) == 0) {
            recusarSeManualOuReuso(
                    atual,
                    refreshTokenRepository.revokedAtDe(atual.getId()),
                    refreshTokenRepository.motivoRevogacaoDe(atual.getId()),
                    agora);
            throw new CredenciaisInvalidasException();
        }
        String novoToken = TokenOpaco.gerar();
        Instant inicio = atual.getSessaoIniciadaEm() != null ? atual.getSessaoIniciadaEm() : atual.getCreatedAt();
        String dispositivoSucessor = dispositivo != null ? dispositivo : atual.getDispositivo();
        RefreshToken novo = atual.getOrigem() == OrigemSessao.MCP
                ? RefreshToken.paraAgente(UUID.randomUUID(), atual.getUsuarioId(), TokenOpaco.hash(novoToken),
                        agora.plus(securityProperties.jwt().ttlRefresh(true)), agora, atual.getRotulo(), atual.getAgenteId())
                : new RefreshToken(UUID.randomUUID(), atual.getUsuarioId(), TokenOpaco.hash(novoToken),
                        agora.plus(securityProperties.jwt().ttlRefresh(atual.isLembrar())), agora, atual.isLembrar());
        UUID sessaoId = atual.getSessaoId() != null
                ? atual.getSessaoId()
                : (atual.getOrigem() == OrigemSessao.MCP ? atual.getAgenteId() : UUID.randomUUID());
        novo.atribuirSessao(sessaoId, inicio, dispositivoSucessor);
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
        revogarFamilia(usuarioId, clock.instant(), MotivoRevogacao.SENHA);
    }

    @Transactional(readOnly = true)
    public List<RefreshToken> listarAgentes(UUID usuarioId) {
        return refreshTokenRepository.findAgentesAtivos(usuarioId, clock.instant());
    }

    @Transactional
    public List<RefreshToken> listarSessoesWeb(UUID usuarioId) {
        List<RefreshToken> ativas = refreshTokenRepository.findSessoesWebAtivas(usuarioId, clock.instant());
        for (RefreshToken token : ativas) {
            garantirSessao(token);
        }
        return ativas;
    }

    /**
     * Revoga a cadeia da sessão do usuário. {@code false} só se a sessão nunca existiu para ele.
     * Já encerrada → {@code true} (idempotente).
     */
    @Transactional
    public boolean revogarSessao(UUID usuarioId, UUID sessaoId) {
        if (sessaoId == null
                || !refreshTokenRepository.existsByUsuarioIdAndSessaoIdAndOrigem(
                        usuarioId, sessaoId, OrigemSessao.WEB)) {
            return false;
        }
        sessaoLock.lock(sessaoId);
        Instant agora = clock.instant();
        refreshTokenRepository.revogarSessao(usuarioId, sessaoId, agora, MotivoRevogacao.MANUAL);
        refreshTokenRepository.revogarSessao(usuarioId, sessaoId, agora, MotivoRevogacao.MANUAL);
        return true;
    }

    /** Revoga as sessões WEB ativas, exceto {@code sessaoAtualId}. Agentes MCP ficam de fora. */
    @Transactional
    public void revogarOutrasSessoes(UUID usuarioId, UUID sessaoAtualId) {
        Instant agora = clock.instant();
        List<RefreshToken> ativas = refreshTokenRepository.findSessoesWebAtivas(usuarioId, agora);
        for (RefreshToken token : ativas) {
            garantirSessao(token);
        }
        refreshTokenRepository.flush();
        ativas.stream()
                .map(RefreshToken::getSessaoId)
                .filter(id -> id != null && !sessaoAtualId.equals(id))
                .distinct()
                .sorted()
                .forEach(id -> revogarSessao(usuarioId, id));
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

    private void garantirSessao(RefreshToken token) {
        if (token.getSessaoId() != null) {
            return;
        }
        UUID sessaoId = token.getOrigem() == OrigemSessao.MCP && token.getAgenteId() != null
                ? token.getAgenteId()
                : UUID.randomUUID();
        Instant inicio = token.getSessaoIniciadaEm() != null ? token.getSessaoIniciadaEm() : token.getCreatedAt();
        token.atribuirSessao(sessaoId, inicio, token.getDispositivo());
    }

    /**
     * MANUAL (inclusive token anterior da mesma sessão) → só 401. Caso contrário, reuso como antes.
     * A checagem de MANUAL vem antes da janela de 10 s.
     */
    private void recusarSeManualOuReuso(RefreshToken atual, Instant revogadoEm, MotivoRevogacao motivo, Instant agora) {
        if (foiRevogadaManualmente(atual, motivo)) {
            return;
        }
        reagirAoReuso(atual, revogadoEm, agora);
    }

    private boolean foiRevogadaManualmente(RefreshToken atual, MotivoRevogacao motivo) {
        if (motivo == MotivoRevogacao.MANUAL) {
            return true;
        }
        UUID sessaoId = atual.getSessaoId() != null
                ? atual.getSessaoId()
                : refreshTokenRepository.sessaoIdDe(atual.getId());
        return sessaoId != null && refreshTokenRepository.existeRevogacaoManual(atual.getUsuarioId(), sessaoId);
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
            revogarFamilia(atual.getUsuarioId(), agora, MotivoRevogacao.REUSO);
        }
    }

    private void revogarFamilia(UUID usuarioId, Instant agora, MotivoRevogacao motivo) {
        for (RefreshToken token : refreshTokenRepository.findByUsuarioIdAndRevokedAtIsNull(usuarioId)) {
            token.revogar(agora, motivo);
        }
    }

    public record Rotacao(UUID usuarioId, String novoToken, boolean lembrar, OrigemSessao origem) {

        public Rotacao(UUID usuarioId, String novoToken, boolean lembrar) {
            this(usuarioId, novoToken, lembrar, OrigemSessao.WEB);
        }
    }
}
