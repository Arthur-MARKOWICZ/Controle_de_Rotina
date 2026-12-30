package com.controlerotina.auth.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.dto.AccessTokenResponse;
import com.controlerotina.auth.dto.LoginRequest;
import com.controlerotina.auth.jwt.JwtService;
import com.controlerotina.shared.exception.CredenciaisInvalidasException;
import com.controlerotina.usuario.entity.Usuario;
import com.controlerotina.usuario.repository.UsuarioRepository;

@Service
public class AuthService {

    /**
     * BCrypt de um segredo interno fixo. Usado quando o e-mail não existe,
     * para o custo de matches ser semelhante ao de senha errada (anti-enumeração).
     */
    static final String HASH_FICTICIO =
            "$2a$10$pfs9k8MJv0D1udO63XzLHeLw2Hml7uVrHIBSuElLN7dP9oz.GgXwW";

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AccessTokenRevogacaoService accessTokenRevogacaoService;

    public AuthService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            AccessTokenRevogacaoService accessTokenRevogacaoService
    ) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.accessTokenRevogacaoService = accessTokenRevogacaoService;
    }

    @Transactional
    public SessaoTokens login(LoginRequest request) {
        return login(request, null);
    }

    @Transactional
    public SessaoTokens login(LoginRequest request, String dispositivo) {
        String email = request.email().trim().toLowerCase();
        Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);
        String hashParaComparar = usuario != null ? usuario.getSenhaHash() : HASH_FICTICIO;

        boolean senhaOk = passwordEncoder.matches(request.senha(), hashParaComparar);
        if (usuario == null || !senhaOk) {
            throw new CredenciaisInvalidasException();
        }

        boolean lembrar = Boolean.TRUE.equals(request.lembrar());
        String accessToken = jwtService.emitirAccessToken(usuario.getId());
        String refreshToken = dispositivo == null
                ? refreshTokenService.emitir(usuario.getId(), lembrar)
                : refreshTokenService.emitir(usuario.getId(), lembrar, dispositivo);
        return new SessaoTokens(new AccessTokenResponse(accessToken), refreshToken, lembrar);
    }

    @Transactional(noRollbackFor = CredenciaisInvalidasException.class)
    public SessaoTokens refresh(String refreshTokenBruto) {
        return refresh(refreshTokenBruto, null);
    }

    @Transactional(noRollbackFor = CredenciaisInvalidasException.class)
    public SessaoTokens refresh(String refreshTokenBruto, String dispositivo) {
        RefreshTokenService.Rotacao rotacao = dispositivo == null
                ? refreshTokenService.rotacionar(refreshTokenBruto)
                : refreshTokenService.rotacionar(refreshTokenBruto, dispositivo);
        String accessToken = jwtService.emitirAccessToken(rotacao.usuarioId(), rotacao.origem());
        return new SessaoTokens(new AccessTokenResponse(accessToken), rotacao.novoToken(), rotacao.lembrar());
    }

    @Transactional
    public void logout(String refreshTokenBruto, String accessTokenBruto) {
        refreshTokenService.revogar(refreshTokenBruto);
        revogarAccessToken(accessTokenBruto);
    }

    /** Revoga o access token até ele expirar. Token ausente ou inválido: não faz nada. */
    public void revogarAccessToken(String accessTokenBruto) {
        if (accessTokenBruto == null || accessTokenBruto.isBlank()) {
            return;
        }
        jwtService.extrairClaims(accessTokenBruto).ifPresent(claims ->
                accessTokenRevogacaoService.revogar(claims.jti(), claims.expiresAt())
        );
    }

    public record SessaoTokens(AccessTokenResponse access, String refreshToken, boolean lembrar) {
    }
}
