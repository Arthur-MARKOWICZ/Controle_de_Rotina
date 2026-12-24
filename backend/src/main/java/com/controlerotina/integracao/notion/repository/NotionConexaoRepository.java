package com.controlerotina.integracao.notion.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.integracao.notion.entity.NotionConexao;

public interface NotionConexaoRepository extends JpaRepository<NotionConexao, UUID> {

    Optional<NotionConexao> findByUsuarioId(UUID usuarioId);

    /** Conectar de novo troca o token; duas conexões simultâneas não colidem. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            insert into notion_conexao (id, usuario_id, token_cifrado, created_at)
            values (:id, :usuarioId, :token, :agora)
            on conflict (usuario_id) do update set token_cifrado = excluded.token_cifrado,
                                                   created_at = excluded.created_at
            """, nativeQuery = true)
    void gravar(@Param("id") UUID id, @Param("usuarioId") UUID usuarioId, @Param("token") String tokenCifrado,
            @Param("agora") Instant agora);

    @Transactional
    long deleteByUsuarioId(UUID usuarioId);
}
