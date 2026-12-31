package com.controlerotina.usuario.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.http.HttpStatus.CREATED;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.email.EnviadorEmail;
import com.controlerotina.auth.email.ResumoDiario;
import com.controlerotina.planner.service.PlanoConsultaService;
import com.controlerotina.shared.lock.PostgresAdvisoryLock;
import com.controlerotina.usuario.repository.UsuarioRepository;

/** Envio das 07:00 com banco real, provedor simulado e relógio fixo. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.mail.resend-api-key=re_teste", "app.mail.from=a@x.com",
                "app.mail.app-base-url=https://app.x.com"})
@AutoConfigureTestRestTemplate
@Testcontainers
class ResumoEmailJobIT {

    private static final Instant AGORA = Instant.parse("2026-12-22T10:00:00Z"); // terça, 07:00 BRT
    private static final LocalDate HOJE = LocalDate.of(2026, 12, 22);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        Relogio relogio() {
            return new Relogio();
        }
    }

    static class Relogio extends Clock {
        volatile Instant agora = AGORA;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(agora, zone);
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    @MockitoBean EnviadorEmail enviador;
    @MockitoSpyBean PlanoConsultaService planos;

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired Relogio relogio;
    @Autowired ResumoEmailJob job;
    @Autowired PostgresAdvisoryLock lock;
    @Autowired UsuarioRepository repository;

    private UUID usuarioA;
    private UUID usuarioB;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        jdbc.update("UPDATE usuario SET resumo_email = false, resumo_email_enviado_em = NULL");
        usuarioA = novoUsuario("a-" + UUID.randomUUID() + "@email.com");
        usuarioB = novoUsuario("b-" + UUID.randomUUID() + "@email.com");
    }

    @Test
    void desligadoNaoDeveReceber() {
        comPlano(usuarioA, "APROVADO", "Tarefa");
        atrasada(usuarioA, "Imposto", "2026-12-20T12:00:00Z");

        job.enviarResumos();

        verify(enviador, never()).enviarResumoDiario(anyString(), anyString(), any());
        assertThat(enviadoEm(usuarioA)).isNull();
    }

    @Test
    void ligadoDeveReceberBlocosNaOrdemEAtrasosPorPrazo() {
        ligar(usuarioA);
        UUID plano = plano(usuarioA, "APROVADO");
        bloco(plano, usuarioA, "Segundo", 45, 2);
        bloco(plano, usuarioA, "Primeiro", 90, 1);
        atrasada(usuarioA, "Recente", "2026-12-21T12:00:00Z");
        atrasada(usuarioA, "Antiga", "2026-12-10T12:00:00Z");

        job.enviarResumos();

        ResumoDiario resumo = enviadoPara(usuarioA);
        assertThat(resumo.data()).isEqualTo(HOJE);
        assertThat(resumo.aguardandoAprovacao()).isFalse();
        assertThat(resumo.blocos()).containsExactly(
                new ResumoDiario.Bloco("Primeiro", 90), new ResumoDiario.Bloco("Segundo", 45));
        assertThat(resumo.atrasadas()).containsExactly("Antiga", "Recente");
        assertThat(enviadoEm(usuarioA)).isEqualTo("2026-12-22");
        assertThat(enviadoEm(usuarioB)).isNull();
    }

    @Test
    void rascunhoDeveSerInformadoComoAguardandoAprovacao() {
        ligar(usuarioA);
        comPlano(usuarioA, "RASCUNHO", "Tarefa");

        job.enviarResumos();

        assertThat(enviadoPara(usuarioA).aguardandoAprovacao()).isTrue();
    }

    @Test
    void soAtrasosDeveEnviarSemBlocosESemAvisoDeAprovacao() {
        ligar(usuarioA);
        atrasada(usuarioA, "Imposto", "2026-12-20T12:00:00Z");

        job.enviarResumos();

        ResumoDiario resumo = enviadoPara(usuarioA);
        assertThat(resumo.blocos()).isEmpty();
        assertThat(resumo.aguardandoAprovacao()).isFalse();
        assertThat(resumo.atrasadas()).containsExactly("Imposto");
    }

    @Test
    void nadaAInformarNaoDeveEnviarNemMarcar() {
        ligar(usuarioA);
        plano(usuarioA, "APROVADO");

        job.enviarResumos();

        verify(enviador, never()).enviarResumoDiario(anyString(), anyString(), any());
        assertThat(enviadoEm(usuarioA)).isNull();
    }

    @Test
    void apagadasConcluidasEDeOutroNaoDevemEntrarNosAtrasos() {
        ligar(usuarioA);
        atrasada(usuarioA, "Minha", "2026-12-20T12:00:00Z");
        tarefa(usuarioA, "Apagada", "ATRASADA", "2026-12-20T12:00:00Z", true);
        tarefa(usuarioA, "Feita", "FINALIZADA", "2026-12-20T12:00:00Z", false);
        tarefa(usuarioA, "Pendente", "PENDENTE", "2026-12-30T12:00:00Z", false);
        atrasada(usuarioB, "Alheia", "2026-12-20T12:00:00Z");

        job.enviarResumos();

        assertThat(enviadoPara(usuarioA).atrasadas()).containsExactly("Minha");
        verify(enviador, times(1)).enviarResumoDiario(anyString(), anyString(), any());
    }

    @Test
    void rodadaRepetidaNoMesmoDiaNaoDeveReenviar() {
        ligar(usuarioA);
        comPlano(usuarioA, "APROVADO", "Tarefa");

        job.enviarResumos();
        job.enviarResumos();

        enviadoPara(usuarioA);
    }

    @Test
    void lockOcupadoNaoDeveEnviarNemMarcar() {
        ligar(usuarioA);
        comPlano(usuarioA, "APROVADO", "Tarefa");

        boolean obteve = lock.tryWithLock(ResumoEmailJob.LOCK_RESUMO_EMAIL, job::enviarResumos);

        assertThat(obteve).isTrue();
        verify(enviador, never()).enviarResumoDiario(anyString(), anyString(), any());
        assertThat(enviadoEm(usuarioA)).isNull();
    }

    @Test
    void oDiaDeveVirarNaMeiaNoiteDeBrasiliaENaoDeUtc() {
        ligar(usuarioA);
        atrasada(usuarioA, "Imposto", "2026-12-20T12:00:00Z");

        job.enviarResumos();
        relogio.agora = Instant.parse("2026-12-23T02:59:00Z"); // 23:59 de 22/12 em BRT
        job.enviarResumos();
        verify(enviador, times(1)).enviarResumoDiario(eq(emailDe(usuarioA)), anyString(), any());

        relogio.agora = Instant.parse("2026-12-23T03:00:00Z");
        job.enviarResumos();

        verify(enviador, times(2)).enviarResumoDiario(eq(emailDe(usuarioA)), anyString(), any());
        assertThat(enviadoEm(usuarioA)).isEqualTo("2026-12-23");
    }

    @Test
    void falhaDeEnvioDeUmNaoImpedeOOutroENaoEhReenviada() {
        ligar(usuarioA);
        ligar(usuarioB);
        comPlano(usuarioA, "APROVADO", "Tarefa A");
        comPlano(usuarioB, "APROVADO", "Tarefa B");
        doThrow(new IllegalStateException("provedor fora"))
                .when(enviador).enviarResumoDiario(eq(emailDe(usuarioA)), anyString(), any());

        job.enviarResumos();
        job.enviarResumos();

        enviadoPara(usuarioB);
        verify(enviador, times(1)).enviarResumoDiario(eq(emailDe(usuarioA)), anyString(), any());
        assertThat(jdbc.queryForList("SELECT status FROM plano WHERE usuario_id = ?", String.class, usuarioA))
                .containsExactly("APROVADO");
    }

    @Test
    void erroAoMontarOResumoDeUmNaoImpedeOOutroNemMarcaOQueFalhou() {
        ligar(usuarioA);
        ligar(usuarioB);
        comPlano(usuarioA, "APROVADO", "Tarefa A");
        comPlano(usuarioB, "APROVADO", "Tarefa B");
        doThrow(new IllegalStateException("leitura falhou"))
                .when(planos).buscarPorData(eq(usuarioA), any(), isNull());

        job.enviarResumos();

        enviadoPara(usuarioB);
        verify(enviador, never()).enviarResumoDiario(eq(emailDe(usuarioA)), anyString(), any());
        assertThat(enviadoEm(usuarioA)).isNull();
    }

    @Test
    void marcarEnvioSoVenceUmaVezPorDiaESoComAOpcaoLigada() {
        assertThat(repository.marcarResumoEmail(usuarioA, HOJE)).isZero();
        assertThat(enviadoEm(usuarioA)).isNull();
        ligar(usuarioA);

        assertThat(repository.marcarResumoEmail(usuarioA, HOJE)).isEqualTo(1);
        assertThat(repository.marcarResumoEmail(usuarioA, HOJE)).isZero();
        assertThat(repository.marcarResumoEmail(usuarioA, HOJE.minusDays(1))).isZero();
        assertThat(repository.marcarResumoEmail(usuarioA, HOJE.plusDays(1))).isEqualTo(1);
    }

    /** Exige exatamente um envio para o usuário e devolve o que foi enviado. */
    private ResumoDiario enviadoPara(UUID usuario) {
        ArgumentCaptor<ResumoDiario> resumo = ArgumentCaptor.forClass(ResumoDiario.class);
        verify(enviador, times(1)).enviarResumoDiario(eq(emailDe(usuario)), eq("Ana"), resumo.capture());
        return resumo.getValue();
    }

    @Test
    void contaNaoConfirmadaComResumoJaLigadoDeveContinuarRecebendo() {
        ligar(usuarioA);
        comPlano(usuarioA, "APROVADO", "Tarefa");
        assertThat(jdbc.queryForObject("SELECT email_verificado_em FROM usuario WHERE id = ?",
                java.sql.Timestamp.class, usuarioA)).isNull();

        job.enviarResumos();

        verify(enviador, times(1)).enviarResumoDiario(eq(emailDe(usuarioA)), anyString(), any());
    }

    private UUID novoUsuario(String email) {
        assertThat(restTemplate.postForEntity("/usuarios",
                Map.of("nome", "Ana", "email", email, "senha", "Senha@123"), Map.class).getStatusCode())
                .isEqualTo(CREATED);
        return jdbc.queryForObject("SELECT id FROM usuario WHERE email = ?", UUID.class, email);
    }

    private void ligar(UUID usuario) {
        jdbc.update("UPDATE usuario SET resumo_email = true WHERE id = ?", usuario);
    }

    private String emailDe(UUID usuario) {
        return jdbc.queryForObject("SELECT email FROM usuario WHERE id = ?", String.class, usuario);
    }

    private String enviadoEm(UUID usuario) {
        return jdbc.queryForObject("SELECT resumo_email_enviado_em::text FROM usuario WHERE id = ?",
                String.class, usuario);
    }

    private void comPlano(UUID usuario, String status, String titulo) {
        bloco(plano(usuario, status), usuario, titulo, 30, 1);
    }

    private UUID plano(UUID usuario, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO plano (id, usuario_id, data, versao, status, tem_conflito, gerado_em, created_at, updated_at)
                VALUES (?, ?, ?, 1, ?, false, now(), now(), now())
                """, id, usuario, HOJE, status);
        return id;
    }

    private void bloco(UUID plano, UUID usuario, String titulo, int minutos, int ordem) {
        UUID tarefa = tarefa(usuario, titulo, "PENDENTE", null, false);
        jdbc.update("""
                INSERT INTO bloco_plano (id, plano_id, tarefa_id, duracao_minutos, ordem, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, now(), now())
                """, UUID.randomUUID(), plano, tarefa, minutos, ordem);
    }

    private void atrasada(UUID usuario, String titulo, String prazo) {
        tarefa(usuario, titulo, "ATRASADA", prazo, false);
    }

    private UUID tarefa(UUID usuario, String titulo, String status, String prazo, boolean apagada) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tarefa (id, usuario_id, titulo, descricao, prioridade, prazo, status, duracao_minutos,
                                    created_at, updated_at, deleted_at)
                VALUES (?, ?, ?, '', 'MEDIA', ?, ?, 30, now(), now(), CASE WHEN ? THEN now() END)
                """, id, usuario, titulo, prazo == null ? null : Timestamp.from(Instant.parse(prazo)), status, apagada);
        return id;
    }
}
