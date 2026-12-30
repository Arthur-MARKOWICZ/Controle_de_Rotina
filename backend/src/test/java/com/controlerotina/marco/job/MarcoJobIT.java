package com.controlerotina.marco.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.marco.MarcoCenario;
import com.controlerotina.marco.MarcoCenario.Gravado;
import com.controlerotina.marco.RelogioTeste;
import com.controlerotina.marco.service.MarcoConcessaoService;
import com.controlerotina.shared.lock.PostgresAdvisoryLock;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** Rodada das 04:00 com banco real e relógio parado na terça 29/12/2026. */
@SpringBootTest
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class MarcoJobIT {

    private static final Instant AGORA = Instant.parse("2026-12-29T07:00:00Z");
    private static final LocalDate ULTIMA = LocalDate.of(2026, 12, 21);
    /** Chave definida no design; outra chave deixaria duas instâncias rodarem juntas. */
    private static final long LOCK_MARCOS = 419_218_009L;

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

    @MockitoSpyBean MarcoConcessaoService concessao;

    @Autowired JdbcTemplate jdbc;
    @Autowired MarcoJob job;
    @Autowired PostgresAdvisoryLock lock;
    @Autowired MeterRegistry meterRegistry;

    private MarcoCenario cenario;
    /** O contador acumula entre os testes, que dividem o contexto. */
    private double falhasAntes;

    @BeforeEach
    void setUp() {
        cenario = new MarcoCenario(jdbc);
        cenario.limpar();
        falhasAntes = falhas(meterRegistry);
    }

    @Test
    void primeiraRodadaDeveReconhecerOHistoricoAnteriorComAsDatasReais() {
        UUID usuario = cenario.usuario();
        for (int i = 0; i < 5; i++) {
            cenario.semanaCumprida(usuario, ULTIMA.minusWeeks(i));
        }

        job.verificarMarcos();

        assertThat(cenario.marcos(usuario)).extracting(Gravado::limite, Gravado::alcancadoEm).containsExactly(
                tuple(1, LocalDate.of(2026, 11, 29)),
                tuple(4, LocalDate.of(2026, 12, 20)));
        assertThat(falhas(meterRegistry) - falhasAntes).isZero();
    }

    @Test
    void contadorDeFalhasDeveExistirZeradoDesdeASubida() {
        MeterRegistry novo = new SimpleMeterRegistry();

        new MarcoJob(null, concessao, lock, novo);

        assertThat(falhas(novo)).isZero();
    }

    @Test
    void lockOcupadoNaoDeveConcederEARodadaSeguinteRecupera() {
        UUID usuario = cenario.usuario();
        cenario.semanaCumprida(usuario, ULTIMA);

        boolean obteve = lock.tryWithLock(LOCK_MARCOS, job::verificarMarcos);

        assertThat(obteve).isTrue();
        verify(concessao, never()).verificar(any());
        assertThat(cenario.marcos(usuario)).isEmpty();

        job.verificarMarcos();
        assertThat(cenario.marcos(usuario)).hasSize(1);
    }

    @Test
    void falhaDeUmUsuarioNaoDeveImpedirOsDemaisNemVazarConteudoNoLog(CapturedOutput saida) {
        UUID antes = cenario.usuario();
        UUID comFalha = cenario.usuario();
        UUID depois = cenario.usuario();
        for (UUID usuario : new UUID[] {antes, comFalha, depois}) {
            cenario.objetivo(usuario, "Objetivo sigiloso");
            cenario.semanaCumprida(usuario, ULTIMA);
        }
        doThrow(new IllegalStateException("falhou em Objetivo sigiloso")).when(concessao).verificar(comFalha);

        assertThatCode(job::verificarMarcos).doesNotThrowAnyException();

        assertThat(cenario.marcos(antes)).hasSize(1);
        assertThat(cenario.marcos(comFalha)).isEmpty();
        assertThat(cenario.marcos(depois)).hasSize(1);
        assertThat(saida.getAll()).contains(comFalha.toString()).doesNotContain("Objetivo sigiloso");
        assertThat(falhas(meterRegistry) - falhasAntes).isEqualTo(1);
    }

    @Test
    void semUsuariosNaoDeveFalharNemGravar() {
        assertThatCode(job::verificarMarcos).doesNotThrowAnyException();

        verify(concessao, never()).verificar(any());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM marco", Long.class)).isZero();
    }

    @Test
    void rodadaRepetidaNaoDeveDuplicarNemAlterarMarcos() {
        UUID usuario = cenario.usuario();
        cenario.semanaCumprida(usuario, ULTIMA);
        job.verificarMarcos();
        var antes = cenario.marcos(usuario);

        job.verificarMarcos();

        assertThat(antes).hasSize(1);
        assertThat(cenario.marcos(usuario)).isEqualTo(antes);
    }

    @Test
    void usuarioSemAtividadeNaoDeveReceberMarcoNemAtrapalharOsOutros() {
        UUID parado = cenario.usuario();
        UUID ativo = cenario.usuario();
        cenario.semanaCumprida(ativo, ULTIMA);

        job.verificarMarcos();

        assertThat(cenario.marcos(parado)).isEmpty();
        assertThat(cenario.marcos(ativo)).hasSize(1);
    }

    @Test
    void deveRodarUmaVezPorDiaAs4HorasDeBrasilia() throws Exception {
        Scheduled agenda = MarcoJob.class.getMethod("verificarMarcos").getAnnotation(Scheduled.class);
        ZonedDateTime meiaNoite = ZonedDateTime.of(LocalDate.of(2026, 12, 29), LocalTime.MIDNIGHT,
                ZoneId.of("America/Sao_Paulo"));

        CronExpression cron = CronExpression.parse(agenda.cron());

        assertThat(agenda.zone()).isEqualTo("America/Sao_Paulo");
        assertThat(cron.next(meiaNoite)).isEqualTo(meiaNoite.withHour(4));
        assertThat(cron.next(meiaNoite.withHour(4))).isEqualTo(meiaNoite.plusDays(1).withHour(4));
    }

    private static double falhas(MeterRegistry registro) {
        return registro.get("rotina.job.falhas").tag("job", "marcos").counter().count();
    }
}
