package com.controlerotina.calendario.repository;

import java.time.Instant;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.calendario.entity.IcalFeed;

public interface IcalFeedRepository extends JpaRepository<IcalFeed, UUID> {

    Optional<IcalFeed> findByTokenHash(String tokenHash);

    /** Upsert: gerações concorrentes não colidem (a última vence) e o horário configurado é mantido. */
    @Modifying
    @Query(value = """
            INSERT INTO ical_feed (usuario_id, token_hash, created_at)
            VALUES (:usuarioId, :tokenHash, :agora)
            ON CONFLICT (usuario_id) DO UPDATE SET token_hash = excluded.token_hash, created_at = excluded.created_at
            """, nativeQuery = true)
    void gravarToken(@Param("usuarioId") UUID usuarioId, @Param("tokenHash") String tokenHash,
            @Param("agora") Instant agora);

    /** @return 0 se o usuário não tem feed. */
    @Modifying
    @Query("update IcalFeed f set f.inicioDia = :inicioDia where f.usuarioId = :usuarioId")
    int configurarInicio(@Param("usuarioId") UUID usuarioId, @Param("inicioDia") LocalTime inicioDia);

    @Modifying
    @Query("delete from IcalFeed f where f.usuarioId = :usuarioId")
    void apagarDoUsuario(@Param("usuarioId") UUID usuarioId);
}
