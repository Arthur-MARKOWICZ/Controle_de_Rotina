package com.controlerotina.calendario;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class IcalGeradorTest {

    private static final Instant AGORA = Instant.parse("2026-12-02T02:30:00Z");
    private static final LocalDate HOJE = LocalDate.of(2026, 12, 1);
    private static final UUID ID_1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ID_2 = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void semInicioDoDiaDeveGerarEventoDeDiaInteiroComDuracaoNoTitulo() {
        String ics = doDia(null, new IcalGerador.Bloco(ID_1, "Estudar", 45));

        assertThat(ics)
                .contains("\r\nDTSTART;VALUE=DATE:20261201\r\n")
                .contains("\r\nSUMMARY:Estudar (45 min)\r\n")
                .contains("\r\nUID:bloco-" + ID_1 + "@controle-rotina\r\n")
                .contains("\r\nDTSTAMP:20261202T023000Z\r\n")
                .doesNotContain("DTSTART:");
    }

    @Test
    void comInicioDoDiaDeveEmpilharBlocosNaOrdemEmBrt() {
        String ics = doDia(LocalTime.of(9, 0),
                new IcalGerador.Bloco(ID_1, "Estudar", 45),
                new IcalGerador.Bloco(ID_2, "Ler", 30));

        assertThat(ics)
                .containsSubsequence(
                        "DTSTART:20261201T120000Z", "DTEND:20261201T124500Z",
                        "DTSTART:20261201T124500Z", "DTEND:20261201T131500Z")
                .doesNotContain("VALUE=DATE");
    }

    @Test
    void blocosQuePassamDaMeiaNoiteDevemCairNoDiaSeguinte() {
        String ics = doDia(LocalTime.of(23, 30),
                new IcalGerador.Bloco(ID_1, "A", 45),
                new IcalGerador.Bloco(ID_2, "B", 30));

        // 23:30 BRT = 02:30Z; o segundo começa 00:15 BRT de 02/12.
        assertThat(ics).containsSubsequence(
                "DTSTART:20261202T023000Z", "DTEND:20261202T031500Z",
                "DTSTART:20261202T031500Z", "DTEND:20261202T034500Z");
    }

    @Test
    void semEventosDeveGerarVcalendarVazioValido() {
        String ics = IcalGerador.gerar(IcalGerador.eventosDoDia(HOJE, LocalTime.of(9, 0), List.of()), AGORA);

        assertThat(ics)
                .startsWith("BEGIN:VCALENDAR\r\n")
                .endsWith("END:VCALENDAR\r\n")
                .contains("\r\nVERSION:2.0\r\n")
                .contains("\r\nPRODID:")
                .doesNotContain("VEVENT");
    }

    @Test
    void deveUsarSomenteCrlfComoFimDeLinha() {
        String ics = doDia(null, new IcalGerador.Bloco(ID_1, "Estudar", 45));

        assertThat(ics.replace("\r\n", "")).doesNotContain("\r", "\n");
    }

    @Test
    void tituloComCaracteresEspeciaisDeveSairEscapadoSemCriarPropriedades() {
        String ics = comTitulo("a,b;c\\d\r\nEND:VEVENT\ne\rf");

        assertThat(desdobrar(ics)).contains("\r\nSUMMARY:a\\,b\\;c\\\\d\\nEND:VEVENT\\ne\\nf\r\n");
        assertThat(ics.split("\r\nEND:VEVENT\r\n", -1)).hasSize(2);
    }

    @Test
    void linhaLongaComAcentosDeveDobrarEm75OctetosSemCorromperCaracteres() {
        String titulo = "Revisão de ações e ligações 📚 ".repeat(12).trim();

        String ics = comTitulo(titulo);

        assertThat(ics.split("\r\n")).allSatisfy(linha -> {
            assertThat(linha.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
            // par substituto partido ao meio não sobrevive à ida e volta em UTF-8
            assertThat(new String(linha.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8)).isEqualTo(linha);
        });
        assertThat(desdobrar(ics)).contains("\r\nSUMMARY:" + titulo + "\r\n");
    }

    @Test
    void linhaDeExatos75OctetosNaoDeveSerDobradaEDe76Deve() {
        String exata = "x".repeat(75 - "SUMMARY:".length());

        assertThat(comTitulo(exata)).contains("\r\nSUMMARY:" + exata + "\r\n");
        assertThat(comTitulo(exata + "y")).contains("\r\nSUMMARY:" + exata + "\r\n y\r\n");
    }

    @Test
    void blocoComHorarioDeveSairNoHorarioIgnorandoOInicioDoDia() {
        String ics = doDia(LocalTime.of(9, 0),
                new IcalGerador.Bloco(ID_1, "Estudar", 60, LocalTime.of(19, 0), false));

        assertThat(ics)
                .contains("DTSTART:20261201T220000Z", "DTEND:20261201T230000Z")
                .doesNotContain("DTSTART:20261201T120000Z", "VALUE=DATE");
    }

    @Test
    void blocoComHorarioSemInicioDoDiaNaoDeveSerDeDiaInteiro() {
        String ics = doDia(null, new IcalGerador.Bloco(ID_1, "Estudar", 60, LocalTime.of(23, 0), false));

        // 23:00 BRT de 01/12 = 02:00Z de 02/12
        assertThat(ics)
                .contains("DTSTART:20261202T020000Z", "DTEND:20261202T030000Z", "SUMMARY:Estudar\r\n")
                .doesNotContain("VALUE=DATE");
    }

    @Test
    void blocoForaDaJanelaNaoDeveSairNoFeed() {
        for (LocalTime inicio : new LocalTime[] {null, LocalTime.of(9, 0)}) {
            String ics = doDia(inicio, new IcalGerador.Bloco(ID_1, "Fora", 90, null, true));

            assertThat(ics).doesNotContain("VEVENT", "Fora");
        }
    }

    private static String doDia(LocalTime inicioDia, IcalGerador.Bloco... blocos) {
        return IcalGerador.gerar(IcalGerador.eventosDoDia(HOJE, inicioDia, List.of(blocos)), AGORA);
    }

    private static String comTitulo(String titulo) {
        return IcalGerador.gerar(
                List.of(IcalGerador.Evento.comHorario("u@controle-rotina", titulo, AGORA, AGORA.plusSeconds(900))),
                AGORA);
    }

    private static String desdobrar(String ics) {
        return ics.replace("\r\n ", "");
    }
}
