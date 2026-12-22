package com.controlerotina.integracao.slack.service;

import java.time.format.DateTimeFormatter;
import java.util.List;

import com.controlerotina.planner.dto.BlocoPlanoResponse;
import com.controlerotina.planner.dto.OrigemBloco;
import com.controlerotina.planner.dto.PlanoResponse;
import com.controlerotina.planner.entity.StatusPlano;

/** Texto do resumo do dia. O card do front mostra {@code slackResumoExemplo.txt}, conferido por teste. */
final class SlackResumoFormatter {

    private static final List<String> DIAS =
            List.of("segunda", "terça", "quarta", "quinta", "sexta", "sábado", "domingo");
    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");

    private SlackResumoFormatter() {
    }

    static String formatar(PlanoResponse plano) {
        StringBuilder texto = new StringBuilder("*Rotina de ")
                .append(DIAS.get(plano.data().getDayOfWeek().getValue() - 1))
                .append(", ").append(DIA_MES.format(plano.data())).append('*');
        int numero = 1;
        for (BlocoPlanoResponse bloco : plano.blocos()) {
            String titulo = bloco.origem() == OrigemBloco.HABITO ? bloco.habito().titulo() : bloco.tarefa().titulo();
            texto.append('\n').append(numero++).append(". ").append(escapar(titulo))
                    .append(", ").append(duracao(bloco.duracaoMinutos()));
        }
        if (plano.status() == StatusPlano.RASCUNHO) {
            texto.append("\n_Plano aguardando sua aprovação_");
        }
        return texto.toString();
    }

    private static String escapar(String titulo) {
        return titulo.replaceAll("\\R", " ")
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static String duracao(int minutos) {
        if (minutos < 60) {
            return minutos + " min";
        }
        int resto = minutos % 60;
        return minutos / 60 + "h" + (resto == 0 ? "" : String.format("%02d", resto));
    }
}
