package com.controlerotina.marco.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.Mockito.verifyNoInteractions;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.email.EnviadorEmail;
import com.controlerotina.marco.MarcoCenario;
import com.controlerotina.marco.MarcoCenario.Gravado;
import com.controlerotina.marco.RelogioTeste;

/** Concessão com banco real e relógio parado na terça 29/12/2026, 04:00 BRT. */
@SpringBootTest
@Testcontainers
class MarcoConcessaoServiceIT {

    private static final Instant AGORA = Instant.parse("2026-12-29T07:00:00Z");
    private static final LocalDate HOJE = LocalDate.of(2026, 12, 29);
    /** Segunda da última semana encerrada (domingo 27/12). */
    private static final LocalDate ULTIMA = LocalDate.of(2026, 12, 21);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        RelogioTeste relogio() {
            return new RelogioTeste(AGORA);
        }
    }

    @MockitoBean EnviadorEmail enviador;

    @Autowired JdbcTemplate jdbc;
    @Autowired RelogioTeste relogio;
    @Autowired TransactionTemplate tx;
    @Autowired MarcoConcessaoService concessao;

    private MarcoCenario cenario;
    private UUID usuario;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        cenario = new MarcoCenario(jdbc);
        usuario = cenario.usuario();
    }

    // ---------- semanas ----------

    @Test
    void deveConcederMarcoDe4ComODomingoDaSemanaQueCompletouOTotalMesmoSemSequencia() {
        cenario.semanaCumprida(usuario, ULTIMA.minusWeeks(5));
        cenario.semanaCumprida(usuario, ULTIMA.minusWeeks(4));
        cenario.semanaCumprida(usuario, ULTIMA.minusWeeks(3));
        cenario.semanaNaoCumprida(usuario, ULTIMA.minusWeeks(2));
        cenario.semanaNaoCumprida(usuario, ULTIMA.minusWeeks(1));
        cenario.semanaCumprida(usuario, ULTIMA);

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).extracting(Gravado::tipo, Gravado::limite, Gravado::alcancadoEm)
                .containsExactly(
                        semanas(1, LocalDate.of(2026, 11, 22)),
                        semanas(4, LocalDate.of(2026, 12, 27)));
    }

    @Test
    void deveConcederSoOMarcoDe1ComTresSemanasCumpridas() {
        for (int i = 0; i < 3; i++) {
            cenario.semanaCumprida(usuario, ULTIMA.minusWeeks(i));
        }

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).extracting(Gravado::tipo, Gravado::limite, Gravado::alcancadoEm)
                .containsExactly(semanas(1, LocalDate.of(2026, 12, 13)));
    }

    @Test
    void deveConcederTodosOsMarcosDeSemanasCom52Cumpridas() {
        LocalDate primeira = ULTIMA.minusWeeks(51);
        for (int i = 0; i < 52; i++) {
            cenario.semanaCumprida(usuario, primeira.plusWeeks(i));
        }

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).extracting(Gravado::tipo, Gravado::limite, Gravado::alcancadoEm)
                .containsExactly(
                        semanas(1, domingo(primeira)),
                        semanas(4, domingo(primeira.plusWeeks(3))),
                        semanas(12, domingo(primeira.plusWeeks(11))),
                        semanas(26, domingo(primeira.plusWeeks(25))),
                        semanas(52, LocalDate.of(2026, 12, 27)));
    }

    @Test
    void naoDeveConcederMarcoPelaSemanaEmAndamento() {
        relogio.agora = Instant.parse("2026-12-28T02:30:00Z"); // domingo 27/12, 23:30 BRT
        cenario.semanaCumprida(usuario, ULTIMA);

        concessao.verificar(usuario);
        assertThat(cenario.marcos(usuario)).isEmpty();

        relogio.agora = Instant.parse("2026-12-28T03:00:00Z"); // segunda 28/12, 00:00 BRT
        concessao.verificar(usuario);
        assertThat(cenario.marcos(usuario)).extracting(Gravado::tipo, Gravado::limite, Gravado::alcancadoEm)
                .containsExactly(semanas(1, LocalDate.of(2026, 12, 27)));
    }

    // ---------- horas ----------

    @Test
    void deveConcederMarcoDe10HorasNoDiaEmQueOAcumuladoChegouA600() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        UUID tarefa = cenario.tarefaEmProgresso(usuario, 900, objetivo);
        cenario.executarAvulsa(usuario, tarefa, 360, LocalDate.of(2026, 12, 1));
        cenario.executarAvulsa(usuario, tarefa, 240, LocalDate.of(2026, 12, 10));

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario))
                .extracting(Gravado::tipo, Gravado::objetivoId, Gravado::limite, Gravado::alcancadoEm)
                .containsExactly(horas(objetivo, 10, LocalDate.of(2026, 12, 10)));
    }

    @Test
    void naoDeveConcederMarcoCom599Minutos() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        UUID tarefa = cenario.tarefaEmProgresso(usuario, 900, objetivo);
        cenario.executarAvulsa(usuario, tarefa, 360, LocalDate.of(2026, 12, 1));
        cenario.executarAvulsa(usuario, tarefa, 239, LocalDate.of(2026, 12, 10));

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).isEmpty();
    }

    @Test
    void deveConcederVariosMarcosDeUmaVezCadaUmComASuaData() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.tarefaFinalizada(usuario, 600, LocalDate.of(2026, 9, 1), objetivo);     // 10h
        cenario.tarefaFinalizada(usuario, 2_400, LocalDate.of(2026, 10, 1), objetivo);  // 50h
        cenario.tarefaFinalizada(usuario, 3_000, LocalDate.of(2026, 11, 1), objetivo);  // 100h
        cenario.tarefaFinalizada(usuario, 9_000, LocalDate.of(2026, 12, 1), objetivo);  // 250h

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario))
                .extracting(Gravado::tipo, Gravado::objetivoId, Gravado::limite, Gravado::alcancadoEm)
                .containsExactly(
                        horas(objetivo, 10, LocalDate.of(2026, 9, 1)),
                        horas(objetivo, 50, LocalDate.of(2026, 10, 1)),
                        horas(objetivo, 100, LocalDate.of(2026, 11, 1)),
                        horas(objetivo, 250, LocalDate.of(2026, 12, 1)));
    }

    @Test
    void deveUsarADataBrtDaVerificacaoQuandoOsMinutosNaoTemData() {
        relogio.agora = Instant.parse("2026-12-30T02:30:00Z"); // 29/12, 23:30 BRT
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.tarefaFinalizada(usuario, 600, null, objetivo);

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario))
                .extracting(Gravado::tipo, Gravado::objetivoId, Gravado::limite, Gravado::alcancadoEm)
                .containsExactly(horas(objetivo, 10, HOJE));
    }

    @Test
    void deveSomarMinutosSemDataAoAcumuladoParaAcharODia() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.tarefaFinalizada(usuario, 360, null, objetivo);
        cenario.tarefaFinalizada(usuario, 240, LocalDate.of(2026, 12, 10), objetivo);

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).extracting(Gravado::limite, Gravado::alcancadoEm)
                .containsExactly(tuple(10, LocalDate.of(2026, 12, 10)));
    }

    @Test
    void deveConcederUmMarcoParaCadaObjetivoDaMesmaTarefa() {
        UUID ingles = cenario.objetivo(usuario, "Inglês");
        UUID viagem = cenario.objetivo(usuario, "Viagem");
        cenario.tarefaFinalizada(usuario, 600, LocalDate.of(2026, 12, 10), ingles, viagem);

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario))
                .extracting(Gravado::tipo, Gravado::objetivoId, Gravado::limite, Gravado::alcancadoEm)
                .containsExactlyInAnyOrder(
                        horas(ingles, 10, LocalDate.of(2026, 12, 10)),
                        horas(viagem, 10, LocalDate.of(2026, 12, 10)));
    }

    @Test
    void deveConcederMarcoDeObjetivoJaArquivado() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.tarefaFinalizada(usuario, 600, LocalDate.of(2026, 12, 10), objetivo);
        cenario.arquivar(objetivo);

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).extracting(Gravado::objetivoId).containsExactly(objetivo);
    }

    // ---------- concessão única e permanente ----------

    @Test
    void verificacaoRepetidaNaoDeveCriarNemAlterarMarcos() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.tarefaFinalizada(usuario, 600, null, objetivo);
        for (int i = 0; i < 4; i++) {
            cenario.semanaCumprida(usuario, ULTIMA.minusWeeks(i));
        }
        concessao.verificar(usuario);
        var antes = cenario.marcos(usuario);
        assertThat(antes).hasSize(3);

        concessao.verificar(usuario);
        relogio.agora = AGORA.plusSeconds(86_400);
        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).isEqualTo(antes);
    }

    @Test
    void devePreservarOMarcoOriginalQuandoAsHorasCaemEVoltam() {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.tarefaFinalizada(usuario, 240, LocalDate.of(2026, 12, 1), objetivo);
        UUID tarefa = cenario.tarefaFinalizada(usuario, 360, LocalDate.of(2026, 12, 10), objetivo);
        concessao.verificar(usuario);
        var antes = cenario.marcos(usuario);
        assertThat(antes).hasSize(1);

        cenario.desvincular(objetivo, tarefa); // sobram 4 horas
        concessao.verificar(usuario);
        assertThat(cenario.marcos(usuario)).isEqualTo(antes);

        cenario.vincular(objetivo, tarefa);
        jdbc.update("UPDATE tarefa SET finalizada_em = ? WHERE id = ?",
                Timestamp.from(Instant.parse("2026-12-20T15:00:00Z")), tarefa);
        concessao.verificar(usuario);
        assertThat(cenario.marcos(usuario)).isEqualTo(antes);
    }

    @Test
    void devePreservarOMarcoDeSemanasQuandoASemanaDeixaDeSerCumprida() {
        cenario.semanaCumprida(usuario, ULTIMA);
        concessao.verificar(usuario);
        var antes = cenario.marcos(usuario);
        assertThat(antes).hasSize(1);

        jdbc.update("DELETE FROM execucao WHERE usuario_id = ?", usuario);
        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).isEqualTo(antes);
    }

    @Test
    void duasVerificacoesConcorrentesDevemGravarCadaMarcoUmaVezSemErro() throws Exception {
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.tarefaFinalizada(usuario, 600, LocalDate.of(2026, 12, 10), objetivo);
        cenario.semanaCumprida(usuario, ULTIMA);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            // A primeira grava e segura a transação aberta: a segunda não vê os marcos e disputa a inserção.
            Future<?> segunda = tx.execute(status -> {
                concessao.verificar(usuario);
                Future<?> concorrente = executor.submit(() -> concessao.verificar(usuario));
                esperarBloqueioOuFim(concorrente);
                return concorrente;
            });

            segunda.get(20, TimeUnit.SECONDS); // relança se a segunda terminou em erro
        } finally {
            executor.shutdownNow();
        }

        assertThat(cenario.marcos(usuario)).extracting(Gravado::tipo, Gravado::limite)
                .containsExactly(
                        tuple("HORAS_OBJETIVO", 10),
                        tuple("SEMANAS_CUMPRIDAS", 1));
    }

    // ---------- efeitos colaterais ----------

    @Test
    void doisMarcosNaoDevemAlterarXpNivelNemEnviarEmail() {
        jdbc.update("UPDATE usuario SET xp_total = 500, nivel = 10 WHERE id = ?", usuario);
        UUID objetivo = cenario.objetivo(usuario, "Inglês");
        cenario.tarefaFinalizada(usuario, 600, LocalDate.of(2026, 12, 10), objetivo);
        cenario.semanaCumprida(usuario, ULTIMA);

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).hasSize(2);
        Map<String, Object> conta = jdbc.queryForMap("SELECT xp_total, nivel FROM usuario WHERE id = ?", usuario);
        assertThat(conta).containsEntry("xp_total", 500).containsEntry("nivel", 10);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM xp_evento WHERE usuario_id = ?", Long.class, usuario))
                .isZero();
        verifyNoInteractions(enviador);
    }

    @Test
    void naoDeveConcederNadaAOutroUsuarioNemPelaAtividadeDele() {
        UUID outro = cenario.usuario();
        UUID objetivoDoOutro = cenario.objetivo(outro, "Alheio");
        cenario.tarefaFinalizada(outro, 600, LocalDate.of(2026, 12, 10), objetivoDoOutro);
        cenario.semanaCumprida(outro, ULTIMA);

        concessao.verificar(usuario);

        assertThat(cenario.marcos(usuario)).isEmpty();
        assertThat(cenario.marcos(outro)).isEmpty();
    }

    private void esperarBloqueioOuFim(Future<?> concorrente) {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!concorrente.isDone() && System.nanoTime() < limite) {
            Long bloqueadas = jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Long.class);
            if (bloqueadas > 0) {
                return;
            }
            Thread.onSpinWait();
        }
    }

    private static LocalDate domingo(LocalDate segunda) {
        return segunda.plusDays(6);
    }

    private static Tuple semanas(int limite, LocalDate data) {
        return tuple("SEMANAS_CUMPRIDAS", limite, data);
    }

    private static Tuple horas(UUID objetivo, int limite, LocalDate data) {
        return tuple("HORAS_OBJETIVO", objetivo, limite, data);
    }
}
