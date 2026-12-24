package com.controlerotina.integracao.notion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.integracao.notion.client.NotionClient.Linha;

/** O que a importação faria com cada linha. Função pura, a mesma na prévia e na gravação. */
public final class NotionPlanejamento {

    private static final int MAXIMO_NOVAS = 500;
    private static final int MAXIMO_TITULO = 120;
    private static final int DURACAO_PADRAO = 30;
    private static final BigDecimal MAXIMO_MINUTOS = BigDecimal.valueOf(6000);
    private static final BigDecimal BLOCO = BigDecimal.valueOf(15);

    public enum Unidade { MINUTOS, HORAS }

    public enum AvisoNotion {
        SEM_ESTIMATIVA, ESTIMATIVA_INVALIDA, ESTIMATIVA_ARREDONDADA, PRAZO_PASSADO, TITULO_CORTADO
    }

    public enum MotivoIgnorada { SEM_TITULO, CONCLUIDA, JA_IMPORTADA }

    public record LinhaPlanejada(String pageId, String titulo, @Nullable Instant prazo, int duracaoMinutos,
            List<AvisoNotion> avisos) {
    }

    public record LinhaIgnorada(String titulo, MotivoIgnorada motivo) {
    }

    public record Plano(List<LinhaPlanejada> novas, List<LinhaIgnorada> ignoradas, int restantes) {
    }

    private NotionPlanejamento() {
    }

    public static Plano planejar(List<Linha> linhas, Set<String> jaImportadas, Unidade unidade, Clock clock) {
        Instant agora = clock.instant();
        List<LinhaPlanejada> novas = new ArrayList<>();
        List<LinhaIgnorada> ignoradas = new ArrayList<>();
        Set<String> vistas = new HashSet<>();
        int restantes = 0;
        for (Linha linha : linhas) {
            // A paginação do Notion pode repetir uma página editada durante a leitura.
            if (!vistas.add(linha.pageId())) {
                continue;
            }
            String titulo = linha.titulo().strip();
            MotivoIgnorada motivo = titulo.isEmpty() ? MotivoIgnorada.SEM_TITULO
                    : linha.concluida() ? MotivoIgnorada.CONCLUIDA
                    : jaImportadas.contains(linha.pageId()) ? MotivoIgnorada.JA_IMPORTADA
                    : null;
            if (motivo != null) {
                ignoradas.add(new LinhaIgnorada(titulo, motivo));
            } else if (novas.size() == MAXIMO_NOVAS) {
                restantes++;
            } else {
                novas.add(planejada(linha, titulo, unidade, agora));
            }
        }
        return new Plano(novas, ignoradas, restantes);
    }

    private static LinhaPlanejada planejada(Linha linha, String titulo, Unidade unidade, Instant agora) {
        List<AvisoNotion> avisos = new ArrayList<>();
        if (titulo.length() > MAXIMO_TITULO) {
            int corte = Character.isHighSurrogate(titulo.charAt(MAXIMO_TITULO - 1)) ? MAXIMO_TITULO - 1
                    : MAXIMO_TITULO;
            titulo = titulo.substring(0, corte).stripTrailing();
            avisos.add(AvisoNotion.TITULO_CORTADO);
        }
        Instant prazo = linha.prazo() == null ? null : instante(linha.prazo());
        if (prazo != null && prazo.isBefore(agora)) {
            prazo = null;
            avisos.add(AvisoNotion.PRAZO_PASSADO);
        }
        int duracao = duracao(linha.estimativa(), unidade, avisos);
        return new LinhaPlanejada(linha.pageId(), titulo, prazo, duracao, List.copyOf(avisos));
    }

    /** Data sem hora vence às 23:59 de Brasília. */
    private static Instant instante(String prazo) {
        return prazo.length() == 10
                ? LocalDate.parse(prazo).atTime(23, 59).atZone(PeriodoBRT.ZONE).toInstant()
                : OffsetDateTime.parse(prazo).toInstant();
    }

    private static int duracao(@Nullable BigDecimal estimativa, Unidade unidade, List<AvisoNotion> avisos) {
        if (estimativa == null) {
            avisos.add(AvisoNotion.SEM_ESTIMATIVA);
            return DURACAO_PADRAO;
        }
        BigDecimal minutos = unidade == Unidade.HORAS ? estimativa.multiply(BigDecimal.valueOf(60)) : estimativa;
        if (minutos.signum() <= 0 || minutos.compareTo(MAXIMO_MINUTOS) > 0) {
            avisos.add(AvisoNotion.ESTIMATIVA_INVALIDA);
            return DURACAO_PADRAO;
        }
        int arredondado = minutos.divide(BLOCO, 0, RoundingMode.CEILING).intValueExact() * BLOCO.intValue();
        if (minutos.compareTo(BigDecimal.valueOf(arredondado)) != 0) {
            avisos.add(AvisoNotion.ESTIMATIVA_ARREDONDADA);
        }
        return arredondado;
    }
}
