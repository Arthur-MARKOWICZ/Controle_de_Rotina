package com.controlerotina.xp;

import java.time.Duration;
import java.time.Instant;

import com.controlerotina.tarefa.entity.Prioridade;

public final class XpMotor {

    private static final double FRACAO_CREDITO_CHEIO = 0.8;

    public static final int XP_CHEIO_METRICA = 10;

    private XpMotor() {
    }

    public static double peso(Prioridade prioridade) {
        return switch (prioridade) {
            case BAIXA -> 1.0;
            case MEDIA -> 1.5;
            case ALTA -> 2.0;
        };
    }

    public static int minutosEfetivos(int duracaoBlocoMinutos, Instant iniciadoEm, Instant concluidoEm) {
        return minutosEfetivos(duracaoBlocoMinutos, iniciadoEm, concluidoEm, 0);
    }

    /** Mesma regra do timer, descontando pausas (Pomodoro) do intervalo bruto. */
    public static int minutosEfetivos(
            int duracaoBlocoMinutos,
            Instant iniciadoEm,
            Instant concluidoEm,
            long segundosPausa
    ) {
        if (duracaoBlocoMinutos <= 0 || iniciadoEm == null || concluidoEm == null) {
            return 0;
        }
        long millis = Duration.between(iniciadoEm, concluidoEm).toMillis() - Math.max(0, segundosPausa) * 1000L;
        if (millis <= 0) {
            return 0;
        }
        int decorridoMin = (int) Math.round(millis / 60_000.0);
        return minutosEfetivos(duracaoBlocoMinutos, decorridoMin);
    }

    /**
     * Mesma regra do timer a partir de minutos já conhecidos (ex.: informados no concluir-direto):
     * crédito cheio a partir de 80% da duração, senão os próprios minutos, com teto na duração.
     */
    public static int minutosEfetivos(int duracaoBlocoMinutos, int minutosDecorridos) {
        if (duracaoBlocoMinutos <= 0 || minutosDecorridos <= 0) {
            return 0;
        }
        if (minutosDecorridos >= duracaoBlocoMinutos * FRACAO_CREDITO_CHEIO) {
            return duracaoBlocoMinutos;
        }
        return Math.min(duracaoBlocoMinutos, minutosDecorridos);
    }

    public static int xpBloco(int minutosEfetivos, Prioridade prioridade) {
        return (int) Math.round(minutosEfetivos * peso(prioridade));
    }

    public static int xpBloco(
            int duracaoBlocoMinutos,
            Instant iniciadoEm,
            Instant concluidoEm,
            Prioridade prioridade
    ) {
        return xpBloco(minutosEfetivos(duracaoBlocoMinutos, iniciadoEm, concluidoEm), prioridade);
    }

    public static int bonusTarefa(int somaMinutosEfetivos, Prioridade prioridade) {
        return (int) Math.round(somaMinutosEfetivos * peso(prioridade) * 0.1);
    }

    /**
     * XP do dia de um hábito de métrica: proporcional ao valor até a meta, mínimo 1 com valor &gt; 0,
     * teto {@link #XP_CHEIO_METRICA}. Meia unidade arredonda para cima.
     */
    public static int xpMetricaDia(int valor, int meta) {
        if (valor <= 0 || meta <= 0) {
            return 0;
        }
        long limitado = Math.min(valor, meta);
        int xp = (int) ((XP_CHEIO_METRICA * limitado * 2 + meta) / (2L * meta));
        return Math.max(1, xp);
    }

    public static int xpParaSubir(int nivel) {
        return 10 * nivel;
    }

    public static ProgressoXp progresso(int xpTotal) {
        int nivel = 1;
        int restante = xpTotal;
        while (restante >= xpParaSubir(nivel)) {
            restante -= xpParaSubir(nivel);
            nivel++;
        }
        return new ProgressoXp(nivel, restante, xpParaSubir(nivel));
    }

    public record ProgressoXp(int nivel, int xpNoNivel, int xpParaProximoNivel) {
    }
}
