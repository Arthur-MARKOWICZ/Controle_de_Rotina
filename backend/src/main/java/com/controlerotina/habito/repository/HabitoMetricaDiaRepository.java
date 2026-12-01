package com.controlerotina.habito.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.controlerotina.habito.entity.HabitoMetricaDia;

public interface HabitoMetricaDiaRepository extends JpaRepository<HabitoMetricaDia, UUID> {

    Optional<HabitoMetricaDia> findByHabitoIdAndData(UUID habitoId, LocalDate data);

    List<HabitoMetricaDia> findByHabitoIdInAndDataBetween(
            Collection<UUID> habitoIds, LocalDate dataDe, LocalDate dataAte);

    List<HabitoMetricaDia> findByHabitoIdAndDataBetweenAndValorGreaterThanOrderByDataDesc(
            UUID habitoId, LocalDate dataDe, LocalDate dataAte, int valorMinimoExclusivo);

    boolean existsByHabitoIdAndDataAndValorGreaterThan(UUID habitoId, LocalDate data, int valorMinimoExclusivo);

    /** Datas com valor &gt; 0 até {@code dataAte}, da mais recente para a mais antiga. */
    @Query("""
            SELECT m.data
              FROM HabitoMetricaDia m
             WHERE m.habitoId = :habitoId
               AND m.data <= :dataAte
               AND m.valor > 0
             ORDER BY m.data DESC
            """)
    List<LocalDate> listarDatasComProgressoAte(
            @Param("habitoId") UUID habitoId,
            @Param("dataAte") LocalDate dataAte
    );

    /** Linhas (habitoId, data) com valor &gt; 0, para a quebra preguiçosa em lote. */
    @Query("""
            SELECT m.habitoId, m.data
              FROM HabitoMetricaDia m
             WHERE m.habitoId IN :habitoIds
               AND m.data IN :datas
               AND m.valor > 0
            """)
    List<Object[]> listarCumprimentosNasDatas(
            @Param("habitoIds") Collection<UUID> habitoIds,
            @Param("datas") Collection<LocalDate> datas
    );
}
