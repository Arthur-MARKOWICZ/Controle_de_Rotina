package com.controlerotina.integracao.slack.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.controlerotina.planner.dto.BlocoPlanoResponse;
import com.controlerotina.planner.dto.HabitoResumoResponse;
import com.controlerotina.planner.dto.OrigemBloco;
import com.controlerotina.planner.dto.PlanoResponse;
import com.controlerotina.planner.dto.TarefaResumoResponse;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;

class SlackResumoFormatterTest {

    private static final LocalDate TERCA = LocalDate.of(2026, 12, 22);
    private static final Path EXEMPLO = Path.of("../frontend/frontend-web/src/integracao/slackResumoExemplo.txt");

    @Test
    void deveProduzirExatamenteOArquivoDeExemplo() throws IOException {
        String texto = SlackResumoFormatter.formatar(
                plano(StatusPlano.RASCUNHO, tarefa("Estudar Cálculo", 90), tarefa("Revisar PR do app", 45)));

        assertThat(texto).isEqualTo(Files.readString(EXEMPLO));
    }

    @Test
    void planoAprovadoNaoDeveFalarEmAprovacao() {
        String texto = SlackResumoFormatter.formatar(plano(StatusPlano.APROVADO, tarefa("A", 30)));

        assertThat(texto).isEqualTo("*Rotina de terça, 22/12*\n1. A, 30 min");
    }

    @Test
    void deveEscaparMarcacaoDoSlackNaOrdemCerta() {
        String texto = SlackResumoFormatter.formatar(
                plano(StatusPlano.APROVADO, tarefa("<!channel> a>b & &lt;", 30)));

        assertThat(texto).contains("1. &lt;!channel&gt; a&gt;b &amp; &amp;lt;, 30 min")
                .doesNotContain("<!channel>");
    }

    @Test
    void quebraDeLinhaNoTituloViraEspaco() {
        String texto = SlackResumoFormatter.formatar(
                plano(StatusPlano.APROVADO, tarefa("linha um\nlinha dois\r\nlinha três", 30)));

        assertThat(texto).contains("1. linha um linha dois linha três, 30 min");
        assertThat(texto.lines()).hasSize(2);
    }

    @Test
    void deveUsarOTituloDoHabitoEManterAOrdemDosBlocos() {
        String texto = SlackResumoFormatter.formatar(
                plano(StatusPlano.APROVADO, habito("Meditar", 15), tarefa("B", 30)));

        assertThat(texto).contains("1. Meditar, 15 min\n2. B, 30 min");
    }

    @ParameterizedTest
    @CsvSource({"1, 1 min", "59, 59 min", "60, 1h", "65, 1h05", "90, 1h30", "120, 2h"})
    void deveFormatarDuracoes(int minutos, String esperado) {
        String texto = SlackResumoFormatter.formatar(plano(StatusPlano.APROVADO, tarefa("A", minutos)));

        assertThat(texto).endsWith("1. A, " + esperado);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "2026-12-26|*Rotina de sábado, 26/12*", "2026-12-27|*Rotina de domingo, 27/12*",
            "2027-01-04|*Rotina de segunda, 04/01*"})
    void cabecalhoUsaODiaDaSemanaSemFeiraEDataComZero(LocalDate data, String cabecalho) {
        String texto = SlackResumoFormatter.formatar(plano(data, StatusPlano.APROVADO, tarefa("A", 30)));

        assertThat(texto.lines().findFirst()).contains(cabecalho);
    }

    private static PlanoResponse plano(StatusPlano status, BlocoPlanoResponse... blocos) {
        return plano(TERCA, status, blocos);
    }

    private static PlanoResponse plano(LocalDate data, StatusPlano status, BlocoPlanoResponse... blocos) {
        Instant agora = Instant.parse("2026-12-22T09:00:00Z");
        List<BlocoPlanoResponse> lista = new ArrayList<>(List.of(blocos));
        return new PlanoResponse(UUID.randomUUID(), data, 1, status, false, null, null, false,
                agora, agora, agora, lista, List.of());
    }

    private static BlocoPlanoResponse tarefa(String titulo, int minutos) {
        UUID id = UUID.randomUUID();
        return new BlocoPlanoResponse(UUID.randomUUID(), minutos, 1, OrigemBloco.TAREFA, id, null,
                new TarefaResumoResponse(id, titulo, Prioridade.MEDIA, StatusTarefa.PENDENTE, minutos, null, null,
                        null, List.of(), false),
                null, null, false, false, null);
    }

    private static BlocoPlanoResponse habito(String titulo, int minutos) {
        UUID id = UUID.randomUUID();
        return new BlocoPlanoResponse(UUID.randomUUID(), minutos, 1, OrigemBloco.HABITO, null, id, null,
                new HabitoResumoResponse(id, titulo, null, 0, Set.of()), null, false, false, null);
    }
}
