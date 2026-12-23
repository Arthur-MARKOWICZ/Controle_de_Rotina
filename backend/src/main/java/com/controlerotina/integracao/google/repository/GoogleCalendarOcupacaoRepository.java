package com.controlerotina.integracao.google.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.integracao.google.entity.GoogleCalendarOcupacao;

public interface GoogleCalendarOcupacaoRepository
        extends JpaRepository<GoogleCalendarOcupacao, GoogleCalendarOcupacao.Id_> {

    /** Só conta conexão {@code ATIVA} com janela configurada. */
    @Query("""
            select o from GoogleCalendarOcupacao o, GoogleCalendarConexao c
             where c.id = o.conexaoId and c.usuarioId = :usuarioId
               and c.situacao = com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle.ATIVA
               and c.ocupacaoInicio is not null
               and o.data between :de and :ate
            """)
    List<GoogleCalendarOcupacao> buscarAtivasDoUsuario(@Param("usuarioId") UUID usuarioId,
            @Param("de") LocalDate de, @Param("ate") LocalDate ate);

    /** Troca o período inteiro de uma vez; dias fora dele ficam. */
    @Transactional
    default void substituir(UUID conexaoId, LocalDate de, LocalDate ate, Map<LocalDate, Integer> minutosPorDia) {
        deletarPeriodo(conexaoId, de, ate);
        saveAll(minutosPorDia.entrySet().stream()
                .map(e -> new GoogleCalendarOcupacao(conexaoId, e.getKey(), e.getValue()))
                .toList());
    }

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from GoogleCalendarOcupacao o where o.conexaoId = :conexaoId and o.data between :de and :ate")
    int deletarPeriodo(@Param("conexaoId") UUID conexaoId, @Param("de") LocalDate de, @Param("ate") LocalDate ate);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from GoogleCalendarOcupacao o where o.conexaoId = :conexaoId")
    int deletarPorConexaoId(@Param("conexaoId") UUID conexaoId);
}
