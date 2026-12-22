package com.controlerotina.integracao.slack.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.integracao.slack.entity.SituacaoConexaoSlack;
import com.controlerotina.integracao.slack.entity.SlackConexao;

/** Escritas depois de chamar o Slack são UPDATEs: não recriam uma conexão apagada enquanto isso. */
public interface SlackConexaoRepository extends JpaRepository<SlackConexao, UUID> {

    Optional<SlackConexao> findByUsuarioId(UUID usuarioId);

    List<SlackConexao> findBySituacaoOrderByCreatedAt(SituacaoConexaoSlack situacao);

    /** Reserva o envio do dia: devolve 0 se o dia (ou um posterior) já foi reservado. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update SlackConexao c
               set c.ultimoEnvio = :dia
             where c.id = :id and (c.ultimoEnvio is null or c.ultimoEnvio < :dia)
            """)
    int marcarEnvio(@Param("id") UUID id, @Param("dia") LocalDate dia);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update SlackConexao c set c.canal = :canal, c.canalId = :canalId, c.erroEnvio = null where c.id = :id")
    int atualizarDestino(@Param("id") UUID id, @Param("canal") @Nullable String canal,
            @Param("canalId") @Nullable String canalId);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update SlackConexao c set c.erroEnvio = :erro where c.id = :id")
    int registrarErro(@Param("id") UUID id, @Param("erro") @Nullable String erro);

    /** Só revoga se o token ainda é o que o Slack recusou (uma reconexão pode ter acontecido). */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update SlackConexao c
               set c.situacao = com.controlerotina.integracao.slack.entity.SituacaoConexaoSlack.REVOGADA
             where c.id = :id and c.botTokenCifrado = :token
            """)
    int revogar(@Param("id") UUID id, @Param("token") String botTokenCifrado);
}
