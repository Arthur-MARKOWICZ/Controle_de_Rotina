package com.controlerotina.execucao.service;

import java.time.Clock;
import java.time.Instant;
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
    private final Clock clock;

    public ExecucaoPausaLeitura(ExecucaoPausaRepository pausaRepository, Clock clock) {
        this.pausaRepository = pausaRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CumprimentoHabitoLinha> aplicar(List<CumprimentoHabitoLinha> linhas) {
        Map<UUID, Instant> inicioPorExecucao = new HashMap<>();
        for (CumprimentoHabitoLinha linha : linhas) {
            if (linha.execucaoId() != null) {
                inicioPorExecucao.put(linha.execucaoId(), linha.iniciadoEm());
            }
        }
        if (inicioPorExecucao.isEmpty()) {
            return linhas;
        }
        Map<UUID, Integer> segundos = segundosPorExecucao(inicioPorExecucao);
        return linhas.stream()
                .map(linha -> linha.execucaoId() == null
                        ? linha
                        : linha.comSegundosPausa(segundos.getOrDefault(linha.execucaoId(), 0)))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<UUID, Integer> segundosPorExecucao(Map<UUID, Instant> inicioPorExecucao) {
        if (inicioPorExecucao == null || inicioPorExecucao.isEmpty()) {
            return Map.of();
        }
        List<ExecucaoPausa> pausas = pausaRepository.findByExecucaoIdIn(inicioPorExecucao.keySet());
        Map<UUID, Integer> totais = new HashMap<>();
        Instant agora = clock.instant();
        for (ExecucaoPausa pausa : pausas) {
            Instant iniciadoEm = inicioPorExecucao.get(pausa.getExecucaoId());
            if (!ExecucaoPausaCalculo.daTentativaAtual(pausa, iniciadoEm)) {
                continue;
            }
            int atual = totais.getOrDefault(pausa.getExecucaoId(), 0);
            long soma = (long) atual + ExecucaoPausaCalculo.segundosNoIntervalo(pausa, agora);
            totais.put(pausa.getExecucaoId(), (int) Math.min(Integer.MAX_VALUE, soma));
        }
        return totais;
    }
}
