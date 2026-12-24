package com.controlerotina.execucao.service;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.controlerotina.execucao.entity.ExecucaoPausa;
import com.controlerotina.execucao.repository.CumprimentoHabitoLinha;
import com.controlerotina.execucao.repository.ExecucaoPausaRepository;

@Service
public class ExecucaoPausaLeitura {

    private final ExecucaoPausaRepository pausaRepository;

    public ExecucaoPausaLeitura(ExecucaoPausaRepository pausaRepository) {
        this.pausaRepository = pausaRepository;
    }

    @Transactional(readOnly = true)
    public List<CumprimentoHabitoLinha> aplicar(List<CumprimentoHabitoLinha> linhas) {
        List<UUID> ids = linhas.stream()
                .map(CumprimentoHabitoLinha::execucaoId)
                .filter(id -> id != null)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return linhas;
        }
        Map<UUID, Integer> segundos = segundosPorExecucao(ids);
        return linhas.stream()
                .map(linha -> linha.execucaoId() == null
                        ? linha
                        : linha.comSegundosPausa(segundos.getOrDefault(linha.execucaoId(), 0)))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<UUID, Integer> segundosPorExecucao(Collection<UUID> execucaoIds) {
        if (execucaoIds == null || execucaoIds.isEmpty()) {
            return Map.of();
        }
        List<ExecucaoPausa> pausas = pausaRepository.findByExecucaoIdIn(execucaoIds);
        Map<UUID, Integer> totais = new HashMap<>();
        Instant agora = Instant.now();
        for (ExecucaoPausa pausa : pausas) {
            int atual = totais.getOrDefault(pausa.getExecucaoId(), 0);
            long soma = (long) atual + ExecucaoPausaCalculo.segundosNoIntervalo(pausa, agora);
            totais.put(pausa.getExecucaoId(), (int) Math.min(Integer.MAX_VALUE, soma));
        }
        return totais;
    }
}
