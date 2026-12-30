package com.controlerotina.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.auth.entity.EmailVerificacaoToken;

public interface EmailVerificacaoTokenRepository extends JpaRepository<EmailVerificacaoToken, UUID> {

    Optional<EmailVerificacaoToken> findByTokenHash(String tokenHash);

    Optional<EmailVerificacaoToken> findFirstByUsuarioIdOrderByCreatedAtDesc(UUID usuarioId);

    long countByUsuarioIdAndCreatedAtAfter(UUID usuarioId, Instant desde);

    /** Marca como usado só se ainda válido; devolve 0 se já usado, vencido ou inexistente (vence uma só requisição). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update EmailVerificacaoToken t set t.usedAt = :agora
            where t.tokenHash = :hash and t.usedAt is null and t.expiresAt > :agora
            """)
    int consumir(@Param("hash") String hash, @Param("agora") Instant agora);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update EmailVerificacaoToken t set t.usedAt = :agora where t.usuarioId = :usuarioId and t.usedAt is null")
    int invalidarPendentes(@Param("usuarioId") UUID usuarioId, @Param("agora") Instant agora);

    /** Pela criação, não pelo uso: as linhas contam os envios da janela de 24 h. */
    @Modifying(clearAutomatically = true)
    @Query("delete from EmailVerificacaoToken t where t.createdAt < :limite")
    int deleteCriadosAntesDe(@Param("limite") Instant limite);
}
