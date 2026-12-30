package com.controlerotina.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.entity.SenhaRedefinicaoToken;
import com.controlerotina.auth.repository.SenhaRedefinicaoTokenRepository;
import com.controlerotina.calendario.service.IcalFeedService;
import com.controlerotina.shared.exception.TokenRedefinicaoInvalidoException;
import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;

@Service
public class SenhaRedefinicaoService {

    static final Duration VALIDADE = Duration.ofMinutes(30);
    static final Duration INTERVALO_MINIMO = Duration.ofSeconds(60);
    static final Duration JANELA_RETENCAO = Duration.ofDays(7);

    private final SenhaRedefinicaoTokenRepository tokenRepository;
    private final UsuarioRepository usuarioRepository;
    private final RefreshTokenService refreshTokenService;
    private final IcalFeedService icalFeedService;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    public SenhaRedefinicaoService(
            SenhaRedefinicaoTokenRepository tokenRepository,
            UsuarioRepository usuarioRepository,
            RefreshTokenService refreshTokenService,
            IcalFeedService icalFeedService,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher eventos,
            Clock clock
    ) {
        this.tokenRepository = tokenRepository;
        this.usuarioRepository = usuarioRepository;
        this.refreshTokenService = refreshTokenService;
        this.icalFeedService = icalFeedService;
        this.passwordEncoder = passwordEncoder;
        this.eventos = eventos;
        this.clock = clock;
    }

    /**
     * Conta inexistente ou pedido dentro do intervalo: não faz nada (o chamador responde 202 igual).
     * shortcut: dois pedidos simultâneos podem passar juntos pelo intervalo; vale o último token, o primeiro
     * é invalidado, então só há um e-mail extra. Travar a linha do usuário se isso virar abuso.
     */
    @Transactional
    public void solicitar(String emailBruto) {
        String email = emailBruto.trim().toLowerCase();
        Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);
        if (usuario == null) {
            return;
        }
        Instant agora = clock.instant();
        boolean dentroDoIntervalo = tokenRepository.findFirstByUsuarioIdOrderByCreatedAtDesc(usuario.getId())
                .map(ultimo -> ultimo.getCreatedAt().plus(INTERVALO_MINIMO).isAfter(agora))
                .orElse(false);
        if (dentroDoIntervalo) {
            return;
        }
        tokenRepository.invalidarPendentes(usuario.getId(), agora);
        String token = TokenOpaco.gerar();
        tokenRepository.save(new SenhaRedefinicaoToken(
                UUID.randomUUID(), usuario.getId(), TokenOpaco.hash(token), agora.plus(VALIDADE), agora));
        eventos.publishEvent(new SenhaRedefinicaoSolicitadaEvent(usuario.getEmail(), usuario.getNome(), token));
    }

    /** Tudo na mesma transação: se a troca falhar, o token volta a valer. */
    @Transactional
    public void redefinir(String token, String novaSenha) {
        Instant agora = clock.instant();
        String hash = TokenOpaco.hash(token);
        if (tokenRepository.consumir(hash, agora) == 0) {
            throw new TokenRedefinicaoInvalidoException();
        }
        SenhaRedefinicaoToken usado = tokenRepository.findByTokenHash(hash)
                .orElseThrow(TokenRedefinicaoInvalidoException::new);
        Usuario usuario = usuarioRepository.findByIdForUpdate(usado.getUsuarioId())
                .orElseThrow(TokenRedefinicaoInvalidoException::new);
        usuario.atualizar(null, null, passwordEncoder.encode(novaSenha), agora);
        // O link chegou por e-mail: prova o acesso ao endereço.
        usuario.confirmarEmail(agora);
        // Quem redefine é o dono do endereço, que pode não ser quem criou a conta.
        usuario.desligarResumoEmail();
        refreshTokenService.revogarTodos(usuario.getId());
        icalFeedService.desativar(usuario.getId());
    }

    @Transactional
    public int limparAntigos() {
        return tokenRepository.deleteVencidosOuUsadosAntesDe(clock.instant().minus(JANELA_RETENCAO));
    }
}
