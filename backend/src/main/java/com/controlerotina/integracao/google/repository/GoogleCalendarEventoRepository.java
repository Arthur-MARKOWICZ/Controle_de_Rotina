package com.controlerotina.integracao.google.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.integracao.google.entity.GoogleCalendarEvento;

public interface GoogleCalendarEventoRepository extends JpaRepository<GoogleCalendarEvento, UUID> {

    List<GoogleCalendarEvento> findByConexaoId(UUID conexaoId);

    /** Descarta todos os vínculos da conexão (calendário recriado ou trocado). */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from GoogleCalendarEvento e where e.conexaoId = :conexaoId")
    int deletarPorConexaoId(@Param("conexaoId") UUID conexaoId);
}
