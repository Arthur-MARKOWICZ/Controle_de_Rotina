package com.controlerotina.marco.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.marco.SemanasCumpridas;
import com.controlerotina.marco.dto.MarcoResponse;
import com.controlerotina.marco.entity.Marco;

public interface MarcoRepository extends JpaRepository<Marco, UUID> {

    List<Marco> findByUsuarioId(UUID usuarioId);

    @Query("""
            SELECT new com.controlerotina.marco.dto.MarcoResponse(
                       m.tipo, m.limite, m.alcancadoEm, m.objetivoId, o.titulo)
              FROM Marco m
              LEFT JOIN Objetivo o ON o.id = m.objetivoId
             WHERE m.usuarioId = :usuarioId
             ORDER BY m.alcancadoEm DESC, m.limite DESC, m.id
            """)
    List<MarcoResponse> listar(@Param("usuarioId") UUID usuarioId);

    /** Não faz nada se o marco já existe, mesmo que outra transação o esteja gravando agora. */
    @Modifying
    @Query(value = """
            INSERT INTO marco (id, usuario_id, tipo, objetivo_id, limite, alcancado_em, created_at)
            VALUES (:id, :usuarioId, :tipo, :objetivoId, :limite, :alcancadoEm, :agora)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void concederSeNovo(
            @Param("id") UUID id,
            @Param("usuarioId") UUID usuarioId,
            @Param("tipo") String tipo,
            @Param("objetivoId") @Nullable UUID objetivoId,
            @Param("limite") int limite,
            @Param("alcancadoEm") LocalDate alcancadoEm,
            @Param("agora") Instant agora
    );

    /** Minutos por dia do plano aprovado de maior versão. Dia com plano sem blocos não aparece. */
    @Query("""
            SELECT new com.controlerotina.marco.SemanasCumpridas$Dia(
                       p.data,
                       SUM(b.duracaoMinutos),
                       SUM(CASE WHEN e.id IS NULL THEN 0 ELSE b.duracaoMinutos END))
              FROM Plano p
              JOIN BlocoPlano b ON b.planoId = p.id
              LEFT JOIN Execucao e ON e.blocoPlanoId = b.id AND e.status = StatusExecucao.CONCLUIDO
             WHERE p.usuarioId = :usuarioId
               AND p.status = StatusPlano.APROVADO
               AND p.versao = (SELECT MAX(v.versao)
                                 FROM Plano v
                                WHERE v.usuarioId = p.usuarioId
                                  AND v.data = p.data
                                  AND v.status = StatusPlano.APROVADO)
             GROUP BY p.data
            """)
    List<SemanasCumpridas.Dia> somarMinutosPlanejados(@Param("usuarioId") UUID usuarioId);
}
