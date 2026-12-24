package com.controlerotina.execucao.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.controlerotina.execucao.dto.EstadoPausa;
import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.execucao.entity.ExecucaoPausa;

/** Soma intervalos de pausa posteriores ao {@code iniciadoEm} atual da execução. */
public final class ExecucaoPausaCalculo {

    private ExecucaoPausaCalculo() {
    }

    public static boolean daTentativaAtual(ExecucaoPausa pausa, Instant iniciadoEm) {
        if (iniciadoEm == null || pausa.getIniciadoEm() == null) {
            return false;
        }
        return !pausa.getIniciadoEm().isBefore(iniciadoEm);
    }

    public static long segundosNoIntervalo(ExecucaoPausa pausa, Instant agora) {
        Instant fim = pausa.getEncerradoEm() != null ? pausa.getEncerradoEm() : agora;
        if (pausa.getIniciadoEm() == null || fim == null) {
            return 0;
        }
        long segundos = Duration.between(pausa.getIniciadoEm(), fim).toSeconds();
        return Math.max(0, segundos);
    }

    public static int segundosEncerrados(Collection<ExecucaoPausa> pausas, Instant iniciadoEm) {
        long total = 0;
        for (ExecucaoPausa pausa : pausas) {
            if (!daTentativaAtual(pausa, iniciadoEm) || pausa.getEncerradoEm() == null) {
                continue;
            }
            total += segundosNoIntervalo(pausa, pausa.getEncerradoEm());
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public static int segundosTotais(Collection<ExecucaoPausa> pausas, Instant iniciadoEm, Instant agora) {
        long total = 0;
        for (ExecucaoPausa pausa : pausas) {
            if (!daTentativaAtual(pausa, iniciadoEm)) {
                continue;
            }
            total += segundosNoIntervalo(pausa, agora);
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public static EstadoPausa estado(Execucao execucao, List<ExecucaoPausa> pausas) {
        Instant iniciadoEm = execucao.getIniciadoEm();
        ExecucaoPausa aberta = null;
        for (ExecucaoPausa pausa : pausas) {
            if (daTentativaAtual(pausa, iniciadoEm) && pausa.isAberta()) {
                aberta = pausa;
                break;
            }
        }
        int acumulados = segundosEncerrados(pausas, iniciadoEm);
        if (aberta == null) {
            return new EstadoPausa(false, null, acumulados);
        }
        return new EstadoPausa(true, aberta.getIniciadoEm(), acumulados);
    }

    public static Map<UUID, Integer> segundosPorExecucao(
            List<Execucao> execucoes,
            List<ExecucaoPausa> pausas,
            Instant agora
    ) {
        Map<UUID, Instant> inicioPorId = new HashMap<>();
        for (Execucao execucao : execucoes) {
            inicioPorId.put(execucao.getId(), execucao.getIniciadoEm());
        }
        Map<UUID, Integer> totais = new HashMap<>();
        for (ExecucaoPausa pausa : pausas) {
            Instant iniciadoEm = inicioPorId.get(pausa.getExecucaoId());
            if (!daTentativaAtual(pausa, iniciadoEm)) {
                continue;
            }
            int atual = totais.getOrDefault(pausa.getExecucaoId(), 0);
            long soma = (long) atual + segundosNoIntervalo(pausa, agora);
            totais.put(pausa.getExecucaoId(), (int) Math.min(Integer.MAX_VALUE, soma));
        }
        return totais;
    }
}
