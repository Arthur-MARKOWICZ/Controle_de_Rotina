package com.controlerotina.objetivo.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.controlerotina.objetivo.entity.ObjetivoLancamento;

public interface ObjetivoLancamentoRepository extends JpaRepository<ObjetivoLancamento, UUID> {

    List<ObjetivoLancamento> findByObjetivoIdIn(Collection<UUID> objetivoIds);

    Optional<ObjetivoLancamento> findByIdAndObjetivoId(UUID id, UUID objetivoId);

    Page<ObjetivoLancamento> findByObjetivoId(UUID objetivoId, Pageable pageable);
}
