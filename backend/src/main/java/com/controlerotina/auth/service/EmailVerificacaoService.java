package com.controlerotina.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.entity.EmailVerificacaoToken;
import com.controlerotina.auth.repository.EmailVerificacaoTokenRepository;
import com.controlerotina.auth.repository.SenhaRedefinicaoTokenRepository;
import com.controlerotina.shared.exception.CredenciaisInvalidasException;
import com.controlerotina.shared.exception.LimiteVerificacaoEmailException;
import com.controlerotina.shared.exception.TokenVerificacaoInvalidoException;
import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;

/**
 * Os limites de envio são contados pelas linhas de token. Quem envia trava a linha do usuário (ou acabou de
 * criá-la), então pedidos simultâneos são contados um após o outro.
 */
@Service
public class EmailVerificacaoService {

    static final Duration VALIDADE = Duration.ofHours(24);
    static final Duration INTERVALO_MINIMO = Duration.ofSeconds(60);
    static final Duration JANELA_TETO = Duration.ofHours(24);
    static final int TETO_ENVIOS = 5;
    static final Duration JANELA_RETENCAO = Duration.ofDays(7);

    private final EmailVerificacaoTokenRepository tokenRepository;
    private final SenhaRedefinicaoTokenRepository senhaTokenRepository;
    private final UsuarioRepository usuarioRepository;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    public EmailVerificacaoService(
            EmailVerificacaoTokenRepository tokenRepository,
            SenhaRedefinicaoTokenRepository senhaTokenRepository,
            UsuarioRepository usuarioRepository,
            ApplicationEventPublisher eventos,
            Clock clock
    ) {
        this.tokenRepository = tokenRepository;
        this.senhaTokenRepository = senhaTokenRepository;
        this.usuarioRepository = usuarioRepository;
        this.eventos = eventos;
        this.clock = clock;
    }

    /** Conta recém-criada. */
    @Transactional
    public void enviarNoCadastro(Usuario usuario) {
        Instant agora = clock.instant();
        if (!tetoAtingido(usuario.getId(), agora)) {
            enviar(usuario, agora);
        }
    }

    /**
     * O usuário já deve estar com o endereço novo e travado. Os links enviados ao endereço antigo (inclusive o de
     * redefinição de senha, que confirmaria o novo) deixam de valer, mesmo que o teto impeça um novo envio.
     */
    @Transactional
    public void aoTrocarEmail(Usuario usuario) {
        Instant agora = clock.instant();
        tokenRepository.invalidarPendentes(usuario.getId(), agora);
        senhaTokenRepository.invalidarPendentes(usuario.getId(), agora);
        if (!tetoAtingido(usuario.getId(), agora)) {
            enviar(usuario, agora);
        }
    }

    @Transactional
    public void reenviar(UUID usuarioId) {
        Usuario usuario = usuarioRepository.findByIdForUpdate(usuarioId)
                .orElseThrow(CredenciaisInvalidasException::new);
        if (usuario.isEmailVerificado()) {
            return;
        }
        Instant agora = clock.instant();
        boolean dentroDoIntervalo = tokenRepository.findFirstByUsuarioIdOrderByCreatedAtDesc(usuarioId)
                .map(ultimo -> ultimo.getCreatedAt().plus(INTERVALO_MINIMO).isAfter(agora))
                .orElse(false);
        if (dentroDoIntervalo || tetoAtingido(usuarioId, agora)) {
            throw new LimiteVerificacaoEmailException();
        }
        enviar(usuario, agora);
    }

    @Transactional
    public void confirmar(String token) {
        Instant agora = clock.instant();
        String hash = TokenOpaco.hash(token);
        EmailVerificacaoToken pedido = tokenRepository.findByTokenHash(hash)
                .orElseThrow(TokenVerificacaoInvalidoException::new);
        // Trava o usuário antes do token, na mesma ordem do reenvio e da troca de e-mail.
        Usuario usuario = usuarioRepository.findByIdForUpdate(pedido.getUsuarioId())
                .orElseThrow(TokenVerificacaoInvalidoException::new);
        if (!pedido.getEmail().equals(usuario.getEmail())) {
            throw new TokenVerificacaoInvalidoException();
        }
        usuario.confirmarEmail(agora);
        // Grava a confirmação e consome o token; se ele não vale mais, a exceção desfaz as duas coisas.
        if (tokenRepository.consumir(hash, agora) == 0) {
            throw new TokenVerificacaoInvalidoException();
        }
    }

    @Transactional
    public int limparAntigos() {
        return tokenRepository.deleteCriadosAntesDe(clock.instant().minus(JANELA_RETENCAO));
    }

    private boolean tetoAtingido(UUID usuarioId, Instant agora) {
        return tokenRepository.countByUsuarioIdAndCreatedAtAfter(usuarioId, agora.minus(JANELA_TETO)) >= TETO_ENVIOS;
    }

    private void enviar(Usuario usuario, Instant agora) {
        tokenRepository.invalidarPendentes(usuario.getId(), agora);
        String token = TokenOpaco.gerar();
        tokenRepository.save(new EmailVerificacaoToken(UUID.randomUUID(), usuario.getId(), usuario.getEmail(),
                TokenOpaco.hash(token), agora.plus(VALIDADE), agora));
        eventos.publishEvent(new EmailVerificacaoSolicitadaEvent(usuario.getEmail(), usuario.getNome(), token));
    }
}
