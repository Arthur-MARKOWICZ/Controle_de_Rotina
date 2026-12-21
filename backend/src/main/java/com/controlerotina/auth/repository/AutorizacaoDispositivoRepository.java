package com.controlerotina.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.auth.entity.AutorizacaoDispositivo;

public interface AutorizacaoDispositivoRepository extends JpaRepository<AutorizacaoDispositivo, UUID> {

    Optional<AutorizacaoDispositivo> findByDeviceCodeHash(String hash);

    Optional<AutorizacaoDispositivo> findByUserCodeHash(String hash);

    /** Decide só se ainda pendente e no prazo; 0 linhas = já decidido, expirado ou inexistente (vence um só). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update AutorizacaoDispositivo a set a.status = com.controlerotina.auth.entity.StatusAutorizacao.APROVADO, a.usuarioId = :usuarioId
            where a.userCodeHash = :hash and a.status = com.controlerotina.auth.entity.StatusAutorizacao.PENDENTE and a.expiresAt > :agora
            """)
    int aprovar(@Param("hash") String hash, @Param("usuarioId") UUID usuarioId, @Param("agora") Instant agora);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update AutorizacaoDispositivo a set a.status = com.controlerotina.auth.entity.StatusAutorizacao.NEGADO, a.usuarioId = :usuarioId
            where a.userCodeHash = :hash and a.status = com.controlerotina.auth.entity.StatusAutorizacao.PENDENTE and a.expiresAt > :agora
            """)
    int negar(@Param("hash") String hash, @Param("usuarioId") UUID usuarioId, @Param("agora") Instant agora);

    /** Registra a consulta só se passou o intervalo mínimo desde a anterior; 0 linhas = polling rápido. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update AutorizacaoDispositivo a set a.ultimaConsultaEm = :agora
            where a.id = :id and (a.ultimaConsultaEm is null or a.ultimaConsultaEm <= :limite)
            """)
    int registrarConsulta(@Param("id") UUID id, @Param("agora") Instant agora, @Param("limite") Instant limite);

    /** Entrega única: só uma chamada passa de APROVADO para ENTREGUE. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update AutorizacaoDispositivo a set a.status = com.controlerotina.auth.entity.StatusAutorizacao.ENTREGUE where a.id = :id and a.status = com.controlerotina.auth.entity.StatusAutorizacao.APROVADO")
    int entregar(@Param("id") UUID id);

    @Modifying(clearAutomatically = true)
    @Query("delete from AutorizacaoDispositivo a where a.expiresAt < :limite")
    int deleteVencidosAntesDe(@Param("limite") Instant limite);
}
