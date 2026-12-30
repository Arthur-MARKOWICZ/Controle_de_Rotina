package com.controlerotina.auth.service;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.auth.dto.SessaoResponse;
import com.controlerotina.auth.entity.RefreshToken;
import com.controlerotina.shared.exception.SessaoException;

@Service
public class SessaoService {

    private final RefreshTokenService refreshTokenService;

    public SessaoService(RefreshTokenService refreshTokenService) {
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional
    public List<SessaoResponse> listar(UUID usuarioId, String refreshCookie) {
        RefreshToken atual = refreshTokenService.sessaoAtualDoCookie(refreshCookie, usuarioId);
        UUID sessaoAtualId = atual == null ? null : atual.getSessaoId();
        if (atual != null && sessaoAtualId == null) {
            // listarSessoesWeb atribui sessão preguiçosa; relê o cookie depois
            refreshTokenService.listarSessoesWeb(usuarioId);
            atual = refreshTokenService.sessaoAtualDoCookie(refreshCookie, usuarioId);
            sessaoAtualId = atual == null ? null : atual.getSessaoId();
        }
        UUID atualId = sessaoAtualId;
        return refreshTokenService.listarSessoesWeb(usuarioId).stream()
                .sorted(ordem(atualId))
                .map(token -> new SessaoResponse(
                        token.getSessaoId(),
                        token.getSessaoIniciadaEm() != null ? token.getSessaoIniciadaEm() : token.getCreatedAt(),
                        token.getUltimoUsoEm(),
                        token.getDispositivo(),
                        atualId != null && atualId.equals(token.getSessaoId())))
                .toList();
    }

    @Transactional
    public void revogar(UUID usuarioId, UUID sessaoId) {
        if (!refreshTokenService.revogarSessao(usuarioId, sessaoId)) {
            throw SessaoException.naoEncontrada();
        }
    }

    @Transactional
    public void revogarOutras(UUID usuarioId, String refreshCookie) {
        RefreshToken atual = refreshTokenService.sessaoAtualDoCookie(refreshCookie, usuarioId);
        if (atual == null) {
            throw SessaoException.atualNaoIdentificada();
        }
        if (atual.getSessaoId() == null) {
            refreshTokenService.listarSessoesWeb(usuarioId);
            atual = refreshTokenService.sessaoAtualDoCookie(refreshCookie, usuarioId);
        }
        if (atual == null || atual.getSessaoId() == null) {
            throw SessaoException.atualNaoIdentificada();
        }
        refreshTokenService.revogarOutrasSessoes(usuarioId, atual.getSessaoId());
    }

    private static Comparator<RefreshToken> ordem(UUID atualId) {
        return Comparator
                .comparing((RefreshToken t) -> atualId != null && atualId.equals(t.getSessaoId()) ? 0 : 1)
                .thenComparing(RefreshToken::getUltimoUsoEm, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(t -> t.getSessaoIniciadaEm() != null ? t.getSessaoIniciadaEm() : t.getCreatedAt(),
                        Comparator.reverseOrder());
    }
}
