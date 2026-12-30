package com.controlerotina.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.auth.entity.SenhaRedefinicaoToken;

public interface SenhaRedefinicaoTokenRepository extends JpaRepository<SenhaRedefinicaoToken, UUID> {

    Optional<SenhaRedefinicaoToken> findByTokenHash(String tokenHash);

    Optional<SenhaRedefinicaoToken> findFirstByUsuarioIdOrderByCreatedAtDesc(UUID usuarioId);

    /**
     * Marca como usado só se ainda válido; devolve 0 se já usado, vencido ou inexistente (vence uma só requisição).
     * Não limpa o contexto: o usuário já travado precisa continuar gerenciado.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            update SenhaRedefinicaoToken t set t.usedAt = :agora
            where t.tokenHash = :hash and t.usedAt is null and t.expiresAt > :agora
            """)
    int consumir(@Param("hash") String hash, @Param("agora") Instant agora);

    /** Um novo pedido invalida os pendentes do usuário. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update SenhaRedefinicaoToken t set t.usedAt = :agora where t.usuarioId = :usuarioId and t.usedAt is null")
    int invalidarPendentes(@Param("usuarioId") UUID usuarioId, @Param("agora") Instant agora);

    @Modifying(clearAutomatically = true)
    @Query("delete from SenhaRedefinicaoToken t where t.expiresAt < :limite or t.usedAt < :limite")
    int deleteVencidosOuUsadosAntesDe(@Param("limite") Instant limite);
}
