package com.controlerotina.usuario.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.service.EmailVerificacaoService;
import com.controlerotina.auth.service.RefreshTokenService;
import com.controlerotina.calendario.service.IcalFeedService;
import com.controlerotina.capacidade.service.CapacidadeSemanalService;
import com.controlerotina.shared.exception.CredenciaisInvalidasException;
import com.controlerotina.shared.exception.EmailJaCadastradoException;
import com.controlerotina.shared.exception.EmailNaoConfirmadoException;
import com.controlerotina.usuario.dto.AtualizarMeRequest;
import com.controlerotina.usuario.dto.CadastroUsuarioRequest;
import com.controlerotina.usuario.dto.ExcluirContaRequest;
import com.controlerotina.usuario.dto.UsuarioResponse;
import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final CapacidadeSemanalService capacidadeSemanalService;
    private final Clock clock;
    private final ApplicationEventPublisher eventos;
    private final RefreshTokenService refreshTokenService;
    private final IcalFeedService icalFeedService;
    private final EmailVerificacaoService emailVerificacaoService;

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            CapacidadeSemanalService capacidadeSemanalService,
            Clock clock,
            ApplicationEventPublisher eventos,
            RefreshTokenService refreshTokenService,
            IcalFeedService icalFeedService,
            EmailVerificacaoService emailVerificacaoService
    ) {
        this.emailVerificacaoService = emailVerificacaoService;
        this.refreshTokenService = refreshTokenService;
        this.icalFeedService = icalFeedService;
        this.eventos = eventos;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.capacidadeSemanalService = capacidadeSemanalService;
        this.clock = clock;
    }

    @Transactional
    public UsuarioResponse cadastrar(CadastroUsuarioRequest request) {
        String email = normalizarEmail(request.email());

        if (usuarioRepository.existsByEmail(email)) {
            throw new EmailJaCadastradoException(email);
        }

        Instant agora = clock.instant();
        Usuario usuario = new Usuario(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(request.senha()),
                request.nome().trim(),
                agora,
                agora
        );

        Usuario salvo;
        try {
            salvo = usuarioRepository.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException ex) {
            // Corrida check-then-act: unique uk_usuario_email → 409, nunca 500.
            if (violaUniqueEmail(ex)) {
                throw new EmailJaCadastradoException(email);
            }
            throw ex;
        }
        // Sem capacidade, o primeiro plano nasceria vazio (plans/negocio/capacidade-inicial-plano-vazio.md).
        capacidadeSemanalService.criarPadraoInicial(salvo.getId());
        emailVerificacaoService.enviarNoCadastro(salvo);
        return UsuarioResponse.from(salvo);
    }

    @Transactional(readOnly = true)
    public UsuarioResponse buscarMe(UUID usuarioId) {
        return UsuarioResponse.from(buscarPorId(usuarioId));
    }

    @Transactional
    public UsuarioResponse atualizarMe(UUID usuarioId, AtualizarMeRequest request) {
        // Lock na linha: sem ele, um PUT /me/resumo-email no meio da troca de e-mail deixaria o resumo ligado.
        Usuario usuario = usuarioRepository.findByIdForUpdate(usuarioId)
                .orElseThrow(CredenciaisInvalidasException::new);

        if (!passwordEncoder.matches(request.senhaAtual(), usuario.getSenhaHash())) {
            throw new CredenciaisInvalidasException();
        }

        String novoNome = request.nome();
        String novoEmail = request.email() != null ? normalizarEmail(request.email()) : null;
        String novaSenhaHash = request.novaSenha() != null
                ? passwordEncoder.encode(request.novaSenha())
                : null;

        if (novoEmail != null && !novoEmail.equals(usuario.getEmail())
                && usuarioRepository.existsByEmail(novoEmail)) {
            throw new EmailJaCadastradoException(novoEmail);
        }

        boolean trocouEmail = novoEmail != null && !novoEmail.equals(usuario.getEmail());
        usuario.atualizar(novoNome, novoEmail, novaSenhaHash, clock.instant());
        try {
            usuarioRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            if (violaUniqueEmail(ex)) {
                throw new EmailJaCadastradoException(novoEmail != null ? novoEmail : usuario.getEmail());
            }
            throw ex;
        }
        if (trocouEmail) {
            emailVerificacaoService.aoTrocarEmail(usuario);
        }
        if (novaSenhaHash != null) {
            refreshTokenService.revogarTodos(usuarioId);
            icalFeedService.desativar(usuarioId);
        }
        return UsuarioResponse.from(usuario);
    }

    @Transactional
    public UsuarioResponse alterarResumoEmail(UUID usuarioId, boolean ativo) {
        // Lock na linha: uma troca de e-mail simultânea desconfirma a conta.
        if (ativo && !usuarioRepository.findByIdForUpdate(usuarioId)
                .orElseThrow(CredenciaisInvalidasException::new)
                .isEmailVerificado()) {
            throw new EmailNaoConfirmadoException();
        }
        usuarioRepository.alterarResumoEmail(usuarioId, ativo);
        return buscarMe(usuarioId);
    }

    /**
     * Apaga a conta e tudo que pertence a ela (cascata do banco, V29) depois de conferir a senha.
     * Senha errada, ausente ou conta que já sumiu: {@link CredenciaisInvalidasException}, sem apagar nada.
     */
    @Transactional
    public void excluirConta(UUID usuarioId, ExcluirContaRequest request) {
        Usuario usuario = buscarPorId(usuarioId);
        String senhaAtual = request.senhaAtual();
        if (senhaAtual == null || senhaAtual.isBlank()
                || !passwordEncoder.matches(senhaAtual, usuario.getSenhaHash())) {
            throw new CredenciaisInvalidasException();
        }
        eventos.publishEvent(new ContaExcluindoEvent(usuarioId));
        if (usuarioRepository.excluirPorId(usuarioId) == 0) {
            throw new CredenciaisInvalidasException();
        }
    }

    private Usuario buscarPorId(UUID usuarioId) {
        return usuarioRepository.findById(usuarioId)
                .orElseThrow(CredenciaisInvalidasException::new);
    }

    private static String normalizarEmail(String email) {
        return email.trim().toLowerCase();
    }

    private static boolean violaUniqueEmail(DataIntegrityViolationException ex) {
        String mensagem = mensagemCompleta(ex).toLowerCase();
        return mensagem.contains("uk_usuario_email");
    }

    private static String mensagemCompleta(Throwable ex) {
        StringBuilder sb = new StringBuilder();
        Throwable atual = ex;
        while (atual != null) {
            if (atual.getMessage() != null) {
                sb.append(' ').append(atual.getMessage());
            }
            atual = atual.getCause();
        }
        return sb.toString();
    }
}
