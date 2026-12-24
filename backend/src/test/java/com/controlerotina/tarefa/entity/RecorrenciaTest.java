package com.controlerotina.tarefa.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RecorrenciaTest {

    @ParameterizedTest(name = "{0} prazo={1} ancora={2} agora={3} -> {4}")
    @CsvSource({
            // atraso: semanal de sexta concluída na terça seguinte
            "SEMANAL, 2027-01-08T18:00:00-03:00, 8,  2027-01-12T12:00:00-03:00, 2027-01-15T18:00:00-03:00",
            // atraso longo: pula todas as datas passadas
            "SEMANAL, 2027-01-08T18:00:00-03:00, 8,  2027-02-01T12:00:00-03:00, 2027-02-05T18:00:00-03:00",
            // antecipado: um período a partir do prazo
            "SEMANAL, 2027-01-15T18:00:00-03:00, 15, 2027-01-12T12:00:00-03:00, 2027-01-22T18:00:00-03:00",
            // virada de mês
            "MENSAL,  2027-01-31T12:00:00-03:00, 31, 2027-01-20T12:00:00-03:00, 2027-02-28T12:00:00-03:00",
            "MENSAL,  2027-02-28T12:00:00-03:00, 31, 2027-02-20T12:00:00-03:00, 2027-03-31T12:00:00-03:00",
            // atraso mensal preserva a âncora ao atravessar fevereiro
            "MENSAL,  2027-01-31T12:00:00-03:00, 31, 2027-03-05T12:00:00-03:00, 2027-03-31T12:00:00-03:00",
            // bissexto
            "MENSAL,  2028-01-31T12:00:00-03:00, 31, 2028-01-20T12:00:00-03:00, 2028-02-29T12:00:00-03:00",
            // virada de ano às 23:30 BRT (já é 01/01 em UTC)
            "DIARIA,  2026-12-31T23:30:00-03:00, 31, 2026-12-31T10:00:00-03:00, 2027-01-01T23:30:00-03:00",
            "MENSAL,  2026-12-31T23:30:00-03:00, 31, 2026-12-31T10:00:00-03:00, 2027-01-31T23:30:00-03:00",
    })
    void deveCalcularProximoPrazoNoCalendarioBrt(
            Recorrencia recorrencia, String prazo, int diaAncora, String agora, String esperado) {
        assertThat(recorrencia.proximoPrazo(instante(prazo), diaAncora, instante(agora)))
                .isEqualTo(instante(esperado));
    }

    @Test
    void deveAvancarMaisUmPeriodoQuandoAProximaDataEIgualAAgora() {
        Instant prazo = instante("2027-01-10T12:00:00-03:00");
        Instant agora = instante("2027-01-11T12:00:00-03:00");

        assertThat(Recorrencia.DIARIA.proximoPrazo(prazo, 10, agora))
                .isEqualTo(instante("2027-01-12T12:00:00-03:00"));
    }

    private static Instant instante(String iso) {
        return OffsetDateTime.parse(iso).toInstant();
    }
}
