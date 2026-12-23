package com.controlerotina.integracao.google.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.integracao.google.entity.GoogleCalendarConexao;
import com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle;

import jakarta.persistence.LockModeType;

public interface GoogleCalendarConexaoRepository extends JpaRepository<GoogleCalendarConexao, UUID> {

    Optional<GoogleCalendarConexao> findByUsuarioId(UUID usuarioId);

    List<GoogleCalendarConexao> findBySituacaoOrderByCreatedAt(SituacaoConexaoGoogle situacao);

    /**
     * Trava da sincronização (design D8): só vence quem encontra a lease vazia ou vencida. Devolve 0 se
     * outra rodada está ativa. Transação própria e curta, nunca segurada durante HTTP.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update GoogleCalendarConexao c
               set c.sincronizandoAte = :ate
             where c.id = :id and (c.sincronizandoAte is null or c.sincronizandoAte < :agora)
            """)
    int adquirirLease(@Param("id") UUID id, @Param("agora") Instant agora, @Param("ate") Instant ate);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update GoogleCalendarConexao c set c.sincronizandoAte = null where c.id = :id")
    int liberarLease(@Param("id") UUID id);

    /** Lê travando a linha até o fim da transação: quem muda janela e ocupação entra em fila. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from GoogleCalendarConexao c where c.id = :id")
    Optional<GoogleCalendarConexao> travarPorId(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from GoogleCalendarConexao c where c.usuarioId = :usuarioId")
    Optional<GoogleCalendarConexao> travarPorUsuarioId(@Param("usuarioId") UUID usuarioId);

    /** Só o calendário: salvar a entidade inteira desfaria janela e permissão mudadas durante a rodada. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update GoogleCalendarConexao c set c.calendarId = :calendarId where c.id = :id")
    int atualizarCalendario(@Param("id") UUID id, @Param("calendarId") String calendarId);
}
