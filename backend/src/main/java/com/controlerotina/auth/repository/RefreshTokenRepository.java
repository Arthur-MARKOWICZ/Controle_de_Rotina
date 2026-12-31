package com.controlerotina.auth.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.auth.entity.MotivoRevogacao;
import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.auth.entity.RefreshToken;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    List<RefreshToken> findByUsuarioIdAndRevokedAtIsNull(UUID usuarioId);

    @Modifying(clearAutomatically = true)
    @Query("""
            delete from RefreshToken r
            where (r.expiresAt < :limite)
               or (r.revokedAt is not null and r.revokedAt < :limite)
            """)
    int deleteExpiradosOuRevogadosAntesDe(@Param("limite") Instant limite);

    @Query("""
            select r from RefreshToken r
            where r.usuarioId = :usuarioId and r.origem = com.controlerotina.auth.entity.OrigemSessao.MCP and r.revokedAt is null and r.expiresAt > :agora
            order by r.createdAt desc
            """)
    List<RefreshToken> findAgentesAtivos(@Param("usuarioId") UUID usuarioId, @Param("agora") Instant agora);

    @Query("""
            select r from RefreshToken r
            where r.usuarioId = :usuarioId
              and r.origem = com.controlerotina.auth.entity.OrigemSessao.WEB
              and r.revokedAt is null
              and r.expiresAt > :agora
            """)
    List<RefreshToken> findSessoesWebAtivas(@Param("usuarioId") UUID usuarioId, @Param("agora") Instant agora);

    List<RefreshToken> findByUsuarioIdAndSessaoId(UUID usuarioId, UUID sessaoId);

    boolean existsByUsuarioIdAndSessaoIdAndOrigem(UUID usuarioId, UUID sessaoId, OrigemSessao origem);

    @Query("""
            select count(r) > 0 from RefreshToken r
            where r.usuarioId = :usuarioId and r.sessaoId = :sessaoId
              and r.motivoRevogacao = com.controlerotina.auth.entity.MotivoRevogacao.MANUAL
            """)
    boolean existeRevogacaoManual(@Param("usuarioId") UUID usuarioId, @Param("sessaoId") UUID sessaoId);

    /** Gasta o token só se ainda ativo; 0 linhas = já gasto ou revogado por outro pedido. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update RefreshToken r
            set r.revokedAt = :agora, r.motivoRevogacao = com.controlerotina.auth.entity.MotivoRevogacao.ROTACAO
            where r.id = :id and r.revokedAt is null
            """)
    int revogarSeAtivo(@Param("id") UUID id, @Param("agora") Instant agora);

    /** Revoga o token só se ainda ativo; não sobrescreve ROTACAO/MANUAL já gravados. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update RefreshToken r
            set r.revokedAt = :agora, r.motivoRevogacao = :motivo
            where r.id = :id and r.revokedAt is null
            """)
    int revogarSeAtivoComMotivo(@Param("id") UUID id, @Param("agora") Instant agora,
            @Param("motivo") MotivoRevogacao motivo);

    /** Revoga tokens ainda ativos da cadeia, qualquer origem. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update RefreshToken r
            set r.revokedAt = :agora, r.motivoRevogacao = :motivo
            where r.usuarioId = :usuarioId and r.sessaoId = :sessaoId and r.revokedAt is null
            """)
    int revogarCadeiaAtiva(@Param("usuarioId") UUID usuarioId, @Param("sessaoId") UUID sessaoId,
            @Param("agora") Instant agora, @Param("motivo") MotivoRevogacao motivo);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update RefreshToken r set r.revokedAt = :agora
            where r.usuarioId = :usuarioId and r.agenteId = :agenteId and r.origem = com.controlerotina.auth.entity.OrigemSessao.MCP
              and r.revokedAt is null and r.expiresAt > :agora
            """)
    int revogarAgente(@Param("usuarioId") UUID usuarioId, @Param("agenteId") UUID agenteId, @Param("agora") Instant agora);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update RefreshToken r
            set r.revokedAt = :agora, r.motivoRevogacao = :motivo
            where r.usuarioId = :usuarioId and r.sessaoId = :sessaoId
              and r.origem = com.controlerotina.auth.entity.OrigemSessao.WEB
              and r.revokedAt is null
            """)
    int revogarSessao(@Param("usuarioId") UUID usuarioId, @Param("sessaoId") UUID sessaoId,
            @Param("agora") Instant agora, @Param("motivo") MotivoRevogacao motivo);

    /** `revoked_at` direto do banco: a entidade carregada antes de perder a corrida ainda o tem nulo. */
    @Query("select r.revokedAt from RefreshToken r where r.id = :id")
    Instant revokedAtDe(@Param("id") UUID id);

    @Query("select r.motivoRevogacao from RefreshToken r where r.id = :id")
    MotivoRevogacao motivoRevogacaoDe(@Param("id") UUID id);

    @Query("select r.sessaoId from RefreshToken r where r.id = :id")
    UUID sessaoIdDe(@Param("id") UUID id);

    /** A rotação cria o sucessor com `created_at` igual ao `revoked_at` do token gasto; logout e revogação não criam.
     * shortcut: login no mesmo instante (ms) do logout conta como sucessor; sem coluna, risco desprezível, upgrade = coluna `substituido_por`. */
    @Query("""
            select count(r) > 0 from RefreshToken r
            where r.usuarioId = :usuarioId and r.origem = :origem and r.createdAt = :instante and r.id <> :id
            """)
    boolean existeSucessorDeRotacao(@Param("usuarioId") UUID usuarioId, @Param("origem") com.controlerotina.auth.entity.OrigemSessao origem,
            @Param("instante") Instant instante, @Param("id") UUID id);
}
