package com.controlerotina.habito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Hábito por quantidade (METRICA): migração, criação, lançamentos, XP vivo, sequência, histórico,
 * do-dia/calendário, isolamento do timer, export e exclusão de conta.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class HabitoMetricaIT {

    private static final String SENHA = "Senha@123";
    /** Terça 2026-11-24 23:50 BRT (já 25/11 em UTC): "hoje" em BRT é 24/11. */
    private static final Instant AGORA = Instant.parse("2026-11-25T02:50:00Z");
    private static final LocalDate HOJE = LocalDate.of(2026, 11, 24);
    private static final List<String> TODOS_OS_DIAS =
            List.of("SEGUNDA", "TERCA", "QUARTA", "QUINTA", "SEXTA", "SABADO", "DOMINGO");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @TestConfiguration
    static class RelogioConfig {
        @Bean
        @Primary
        Relogio relogio() {
            return new Relogio();
        }
    }

    static class Relogio extends Clock {
        Instant agora = AGORA;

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

    @Autowired
    TestRestTemplate restTemplate;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    Relogio relogio;

    private String token;
    private UUID usuarioId;

    @BeforeEach
    void cadastrarELogar() {
        relogio.agora = AGORA;
        Usuario u = novoUsuario();
        token = u.token();
        usuarioId = u.id();
    }

    @AfterEach
    void restaurarRelogio() {
        relogio.agora = AGORA;
    }

    // ---------------------------------------------------------------- migração (1.1)

    @Test
    void migracaoDeveRejeitarCombinacoesInvalidasPorCheck() {
        UUID habitoMetrica = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        Timestamp ts = Timestamp.from(AGORA);

        // METRICA com duração
        assertThatThrownBy(() -> jdbc.update("UPDATE habito SET duracao_minutos = 30 WHERE id = ?", habitoMetrica))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("ck_habito_tipo_campos");
        // TEMPO com meta
        UUID habitoTempo = criarTempo("Correr", 30, TODOS_OS_DIAS);
        assertThatThrownBy(() -> jdbc.update("UPDATE habito SET meta_diaria = 5 WHERE id = ?", habitoTempo))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("ck_habito_tipo_campos");
        // meta 0
        assertThatThrownBy(() -> jdbc.update("UPDATE habito SET meta_diaria = 0 WHERE id = ?", habitoMetrica))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("ck_habito_tipo_campos");
        // unidade vazia
        assertThatThrownBy(() -> jdbc.update("UPDATE habito SET unidade = '  ' WHERE id = ?", habitoMetrica))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("ck_habito_tipo_campos");
        // valor negativo
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO habito_metrica_dia (id, usuario_id, habito_id, data, valor, meta_dia, xp, created_at, updated_at)
                VALUES (?, ?, ?, ?, -1, 20, 0, ?, ?)
                """, UUID.randomUUID(), usuarioId, habitoMetrica, HOJE, ts, ts))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("ck_habito_metrica_dia_valor");
        // novo tipo de evento de XP é aceito
        jdbc.update("""
                INSERT INTO xp_evento (id, usuario_id, tipo, origem_id, quantidade, created_at)
                VALUES (?, ?, 'HABITO_METRICA_DIA', ?, 3, ?)
                """, UUID.randomUUID(), usuarioId, UUID.randomUUID(), ts);
        // (hábito, dia) único
        inserirDia(habitoMetrica, HOJE, 5, 20);
        assertThatThrownBy(() -> inserirDia(habitoMetrica, HOJE, 6, 20))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_habito_metrica_dia_habito_data");
    }

    // ---------------------------------------------------------------- criação / edição (1.2)

    @Test
    void deveCriarSemTipoComoTempo() {
        ResponseEntity<Map> r = criar(Map.of("titulo", "Correr", "duracaoMinutos", 30, "diasSemana", List.of("SEGUNDA")));

        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        assertThat(r.getBody()).containsEntry("tipo", "TEMPO").containsEntry("duracaoMinutos", 30);
        assertThat(r.getBody().get("unidade")).isNull();
        assertThat(r.getBody().get("metaDiaria")).isNull();
    }

    @Test
    void deveCriarMetricaSemDuracao() {
        ResponseEntity<Map> r = criar(Map.of("titulo", "Ler", "tipo", "METRICA", "unidade", "páginas",
                "metaDiaria", 20, "diasSemana", List.of("SEGUNDA")));

        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        assertThat(r.getBody()).containsEntry("tipo", "METRICA").containsEntry("unidade", "páginas")
                .containsEntry("metaDiaria", 20);
        assertThat(r.getBody().get("duracaoMinutos")).isNull();
    }

    @Test
    void deveRetornar400ComMetaMaximaParaMetaInvalida() {
        for (int meta : new int[] {0, -1, 100_001}) {
            ResponseEntity<Map> r = criar(Map.of("titulo", "Ler", "tipo", "METRICA", "unidade", "págs",
                    "metaDiaria", meta, "diasSemana", List.of("SEGUNDA")));

            assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody()).containsEntry("title", "Meta diária inválida").containsEntry("metaMaxima", 100000);
        }
        assertThat(contarHabitos()).isZero();
    }

    @Test
    void deveRetornar400ParaCamposMisturados() {
        ResponseEntity<Map> metricaComDuracao = criar(Map.of("titulo", "Ler", "tipo", "METRICA", "unidade", "págs",
                "metaDiaria", 20, "duracaoMinutos", 30, "diasSemana", List.of("SEGUNDA")));
        ResponseEntity<Map> tempoComMeta = criar(Map.of("titulo", "Correr", "duracaoMinutos", 30, "metaDiaria", 5,
                "diasSemana", List.of("SEGUNDA")));

        assertThat(metricaComDuracao.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(metricaComDuracao.getBody()).containsEntry("title", "Campos incompatíveis com o tipo do hábito");
        assertThat(tempoComMeta.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(tempoComMeta.getBody()).containsEntry("title", "Campos incompatíveis com o tipo do hábito");
        assertThat(contarHabitos()).isZero();
    }

    @Test
    void deveRetornar400ParaUnidadeEmBrancoOuLonga() {
        ResponseEntity<Map> branca = criar(Map.of("titulo", "Ler", "tipo", "METRICA", "unidade", "   ",
                "metaDiaria", 20, "diasSemana", List.of("SEGUNDA")));
        ResponseEntity<Map> longa = criar(Map.of("titulo", "Ler", "tipo", "METRICA", "unidade", "x".repeat(31),
                "metaDiaria", 20, "diasSemana", List.of("SEGUNDA")));

        assertThat(branca.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(longa.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(contarHabitos()).isZero();
    }

    @Test
    void deveRetornar400AoTrocarTipoSemAlterarOHabito() {
        UUID id = criarTempo("Correr", 30, List.of("SEGUNDA"));

        ResponseEntity<Map> r = patch(id, Map.of("tipo", "METRICA"));

        assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(r.getBody()).containsEntry("title", "Tipo do hábito não pode mudar");
        assertThat(jdbc.queryForObject("SELECT tipo FROM habito WHERE id = ?", String.class, id)).isEqualTo("TEMPO");
    }

    @Test
    void deveEditarMetaDeMetricaENaoAceitarDuracaoNela() {
        UUID id = criarMetrica("Ler", "págs", 20, List.of("SEGUNDA"));

        ResponseEntity<Map> ok = patch(id, Map.of("metaDiaria", 30));
        ResponseEntity<Map> duracao = patch(id, Map.of("duracaoMinutos", 30));
        ResponseEntity<Map> metaRuim = patch(id, Map.of("metaDiaria", 0));

        assertThat(ok.getStatusCode()).isEqualTo(OK);
        assertThat(ok.getBody()).containsEntry("metaDiaria", 30);
        assertThat(duracao.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(metaRuim.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(metaRuim.getBody()).containsEntry("title", "Meta diária inválida");
    }

    // ---------------------------------------------------------------- lançamentos (3.2)

    @Test
    void deveLancarAbaixoDaMetaComoParcialComXpEUmUnicoEvento() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);

        ResponseEntity<Map> r = lancar(id, 12);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody()).containsEntry("valor", 12).containsEntry("metaDia", 20)
                .containsEntry("estado", "PARCIAL").containsEntry("superou", false)
                .containsEntry("xpDoDia", 6).containsEntry("xpAnterior", 0).containsEntry("data", "2026-11-24");
        assertThat(xpTotal()).isEqualTo(6);
        assertThat(contarEventosMetrica()).isEqualTo(1);
    }

    @Test
    void deveSomarLancamentosAteSuperarAMetaSemCreditarXpAlemDoTeto() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);

        lancar(id, 10);
        assertThat(xpTotal()).isEqualTo(5);
        lancar(id, 8);
        ResponseEntity<Map> acima = lancar(id, 7);

        assertThat(acima.getBody()).containsEntry("valor", 25).containsEntry("estado", "COMPLETO")
                .containsEntry("superou", true).containsEntry("xpDoDia", 10);
        assertThat(xpTotal()).isEqualTo(10);
        assertThat(contarEventosMetrica()).isEqualTo(1);
        ResponseEntity<Map> maisUm = lancar(id, 5);
        assertThat(maisUm.getBody()).containsEntry("xpDoDia", 10).containsEntry("xpAnterior", 10);
        assertThat(xpTotal()).isEqualTo(10);
    }

    @Test
    void deveDesfazerAteZeroRemovendoEventoEDescendoNivel() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        lancar(id, 20);
        assertThat(jdbc.queryForObject("SELECT nivel FROM usuario WHERE id = ?", Integer.class, usuarioId))
                .isEqualTo(2);

        ResponseEntity<Map> parcial = lancar(id, -15);
        assertThat(parcial.getBody()).containsEntry("valor", 5).containsEntry("xpDoDia", 3).containsEntry("xpAnterior", 10);
        assertThat(xpTotal()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT nivel FROM usuario WHERE id = ?", Integer.class, usuarioId))
                .isEqualTo(1);

        ResponseEntity<Map> zerado = lancar(id, -10);
        assertThat(zerado.getBody()).containsEntry("valor", 0).containsEntry("estado", "VAZIO");
        assertThat(xpTotal()).isZero();
        assertThat(contarEventosMetrica()).isZero();
    }

    @Test
    void deveRetornar400ParaDeltaInvalidoSemAlterarODia() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        lancar(id, 5);

        for (int delta : new int[] {0, 100_001, -100_001}) {
            ResponseEntity<Map> r = lancar(id, delta);
            assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody()).containsEntry("title", "Delta inválido");
        }
        assertThat(valorDoDia(id)).isEqualTo(5);
        assertThat(xpTotal()).isEqualTo(3);
    }

    @Test
    void deveRetornar400QuandoDeltaAusente() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);

        ResponseEntity<Map> r = restTemplate.exchange("/habitos/" + id + "/metrica/lancamentos", HttpMethod.POST,
                autenticado(Map.of()), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
    }

    @Test
    void deveRetornar409ParaHabitoDeTempo() {
        UUID id = criarTempo("Correr", 30, TODOS_OS_DIAS);

        ResponseEntity<Map> r = lancar(id, 5);

        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody()).containsEntry("title", "Hábito não é de métrica");
    }

    @Test
    void deveRetornar404ParaHabitoDeOutroUsuarioE401SemToken() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        Usuario outro = novoUsuario();

        ResponseEntity<Map> r = restTemplate.exchange("/habitos/" + id + "/metrica/lancamentos", HttpMethod.POST,
                autenticado(Map.of("delta", 5), outro.token()), Map.class);
        ResponseEntity<Map> semToken = restTemplate.exchange("/habitos/" + id + "/metrica/lancamentos",
                HttpMethod.POST, json(Map.of("delta", 5)), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody()).containsEntry("title", "Hábito não encontrado");
        assertThat(semToken.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(contarEventosMetrica()).isZero();
    }

    @Test
    void deveRetornar404ParaHabitoRemovidoE409ParaPausadoOuForaDoDia() {
        UUID removido = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        jdbc.update("UPDATE habito SET deleted_at = now() WHERE id = ?", removido);
        UUID pausado = criarMetrica("Flexões", "reps", 10, TODOS_OS_DIAS);
        jdbc.update("UPDATE habito SET status = 'PAUSADO' WHERE id = ?", pausado);
        UUID quarta = criarMetrica("Yoga", "poses", 5, List.of("QUARTA"));

        assertThat(lancar(removido, 5).getStatusCode()).isEqualTo(NOT_FOUND);
        ResponseEntity<Map> p = lancar(pausado, 5);
        assertThat(p.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(p.getBody()).containsEntry("title", "Hábito não elegível");
        ResponseEntity<Map> fora = lancar(quarta, 5);
        assertThat(fora.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(fora.getBody()).containsEntry("title", "Hábito não elegível");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM habito_metrica_dia WHERE usuario_id = ?", Long.class,
                usuarioId)).isZero();
    }

    @Test
    void doisLancamentosConcorrentesDevemSomarEManterUmUnicoEventoConsistente() throws Exception {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch largada = new CountDownLatch(1);
        try {
            Future<ResponseEntity<Map>> a = pool.submit(() -> {
                largada.await();
                return lancar(id, 5);
            });
            Future<ResponseEntity<Map>> b = pool.submit(() -> {
                largada.await();
                return lancar(id, 7);
            });
            largada.countDown();
            assertThat(a.get(30, TimeUnit.SECONDS).getStatusCode()).isEqualTo(OK);
            assertThat(b.get(30, TimeUnit.SECONDS).getStatusCode()).isEqualTo(OK);
        } finally {
            pool.shutdownNow();
        }

        assertThat(valorDoDia(id)).isEqualTo(12);
        assertThat(contarEventosMetrica()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT quantidade FROM xp_evento WHERE usuario_id = ? AND tipo = 'HABITO_METRICA_DIA'",
                Integer.class, usuarioId)).isEqualTo(6);
        assertThat(xpTotal()).isEqualTo(6);
    }

    @Test
    void deveDefinirValorAbsolutoEValidarNegativo() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        lancar(id, 5);

        ResponseEntity<Map> ok = definir(id, 20);
        ResponseEntity<Map> negativo = definir(id, -1);

        assertThat(ok.getStatusCode()).isEqualTo(OK);
        assertThat(ok.getBody()).containsEntry("valor", 20).containsEntry("estado", "COMPLETO")
                .containsEntry("xpDoDia", 10);
        assertThat(negativo.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(negativo.getBody()).containsEntry("title", "Valor inválido");
        assertThat(valorDoDia(id)).isEqualTo(20);
        assertThat(xpTotal()).isEqualTo(10);
    }

    @Test
    void deveManterMetaDoDiaQuandoMetaDoHabitoMudaDepois() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        lancar(id, 15);

        patch(id, Map.of("metaDiaria", 10));
        ResponseEntity<Map> depois = lancar(id, 1);

        assertThat(depois.getBody()).containsEntry("metaDia", 20).containsEntry("estado", "PARCIAL")
                .containsEntry("valor", 16);
    }

    // ---------------------------------------------------------------- sequência

    @Test
    void sequenciaDeveSubirDeTresParaQuatroEVoltarAoDesfazer() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        for (int i = 1; i <= 3; i++) {
            inserirDia(id, HOJE.minusDays(i), 1, 20);
        }
        jdbc.update("UPDATE habito SET streak_atual = 3, melhor_streak = 3 WHERE id = ?", id);

        ResponseEntity<Map> sobe = lancar(id, 1);
        assertThat(sobe.getBody()).containsEntry("streakAtual", 4).containsEntry("melhorStreak", 4);

        ResponseEntity<Map> desfaz = lancar(id, -1);
        assertThat(desfaz.getBody()).containsEntry("streakAtual", 3).containsEntry("melhorStreak", 4);
        assertThat(jdbc.queryForObject("SELECT streak_atual FROM habito WHERE id = ?", Integer.class, id)).isEqualTo(3);
    }

    @Test
    void sequenciaDeveReiniciarQuandoHaDiaAgendadoSemProgresso() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        inserirDia(id, HOJE.minusDays(2), 5, 20);
        jdbc.update("UPDATE habito SET streak_atual = 4, melhor_streak = 4 WHERE id = ?", id);

        ResponseEntity<Map> r = lancar(id, 1);

        assertThat(r.getBody()).containsEntry("streakAtual", 1).containsEntry("melhorStreak", 4);
    }

    // ---------------------------------------------------------------- histórico (3.3)

    @Test
    void historicoDeveListarParcialESuperouEmOrdemDecrescente() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        inserirDia(id, LocalDate.of(2026, 11, 16), 12, 20);
        inserirDia(id, LocalDate.of(2026, 11, 18), 25, 20);
        inserirDia(id, LocalDate.of(2026, 11, 17), 0, 20);

        ResponseEntity<List> r = historico(id, "");

        assertThat(r.getStatusCode()).isEqualTo(OK);
        List<Map<String, Object>> itens = r.getBody();
        assertThat(itens).hasSize(2);
        assertThat(itens.get(0)).containsEntry("data", "2026-11-18").containsEntry("estado", "COMPLETO")
                .containsEntry("superou", true).containsEntry("valor", 25).containsEntry("metaDia", 20);
        assertThat(itens.get(1)).containsEntry("data", "2026-11-16").containsEntry("estado", "PARCIAL")
                .containsEntry("superou", false);
    }

    @Test
    void historicoSemRegistrosDeveRetornarListaVazia() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);

        ResponseEntity<List> r = historico(id, "");

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody()).isEmpty();
    }

    @Test
    void historicoDeveRetornar400ParaIntervaloInvalido() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);

        for (String query : new String[] {
                "?dataDe=2026-11-01",
                "?dataDe=2026-11-10&dataAte=2026-11-01",
                "?dataDe=2025-01-01&dataAte=2026-01-02"}) {
            ResponseEntity<Map> r = restTemplate.exchange("/habitos/" + id + "/metrica/historico" + query,
                    HttpMethod.GET, autenticado(null), Map.class);
            assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody()).containsEntry("title", "Intervalo inválido");
        }
    }

    @Test
    void historicoDeHabitoDeOutroUsuarioDeveRetornar404() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        Usuario outro = novoUsuario();

        ResponseEntity<Map> r = restTemplate.exchange("/habitos/" + id + "/metrica/historico", HttpMethod.GET,
                autenticado(null, outro.token()), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody()).containsEntry("title", "Hábito não encontrado");
    }

    @Test
    void historicoDeHabitoDeTempoDeveRetornar409() {
        UUID id = criarTempo("Correr", 30, TODOS_OS_DIAS);

        ResponseEntity<Map> r = restTemplate.exchange("/habitos/" + id + "/metrica/historico", HttpMethod.GET,
                autenticado(null), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody()).containsEntry("title", "Hábito não é de métrica");
    }

    @Test
    void historicoDevePreservarMetaDoDiaDepoisDeEditarAMeta() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        lancar(id, 15);
        patch(id, Map.of("metaDiaria", 10));

        List<Map<String, Object>> itens = historico(id, "").getBody();

        assertThat(itens).hasSize(1);
        assertThat(itens.get(0)).containsEntry("metaDia", 20).containsEntry("estado", "PARCIAL")
                .containsEntry("xp", 8);
    }

    // ---------------------------------------------------------------- isolamento do timer (4.1)

    @Test
    void iniciarEConcluirDiretoDevemRetornar409SemCriarExecucaoBlocoOuXp() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);

        ResponseEntity<Map> iniciar = restTemplate.exchange("/habitos/" + id + "/iniciar", HttpMethod.POST,
                autenticado(null), Map.class);
        ResponseEntity<Map> concluir = restTemplate.exchange("/habitos/" + id + "/concluir-direto", HttpMethod.POST,
                autenticado(null), Map.class);

        assertThat(iniciar.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(iniciar.getBody()).containsEntry("title", "Hábito de métrica não usa timer");
        assertThat(concluir.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(concluir.getBody()).containsEntry("title", "Hábito de métrica não usa timer");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM execucao WHERE usuario_id = ?", Long.class, usuarioId)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bloco_plano WHERE habito_id = ?", Long.class, id)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM xp_evento WHERE usuario_id = ?", Long.class, usuarioId)).isZero();
    }

    // ---------------------------------------------------------------- do-dia / calendário (4.2)

    @Test
    void doDiaDeveTrazerMetricaComValorEEstadoESemDuracao() {
        UUID metrica = criarMetrica("Ler", "páginas", 20, TODOS_OS_DIAS);
        UUID tempo = criarTempo("Correr", 30, TODOS_OS_DIAS);
        lancar(metrica, 12);

        List<Map<String, Object>> itens = doDia(HOJE);

        Map<String, Object> m = porId(itens, metrica);
        assertThat(m).containsEntry("tipo", "METRICA").containsEntry("unidade", "páginas")
                .containsEntry("metaDiaria", 20).containsEntry("valor", 12).containsEntry("estado", "PARCIAL")
                .containsEntry("superou", false).containsEntry("xpDoDia", 6).containsEntry("cumprido", true)
                .containsEntry("noPlanoAprovado", false);
        assertThat(m.get("duracaoMinutos")).isNull();
        Map<String, Object> t = porId(itens, tempo);
        assertThat(t).containsEntry("tipo", "TEMPO").containsEntry("duracaoMinutos", 30)
                .containsEntry("cumprido", false);
        assertThat(t.get("valor")).isNull();
        assertThat(t.get("estado")).isNull();
        assertThat(t.get("unidade")).isNull();
    }

    @Test
    void doDiaSemLancamentoDeveSerVazioENaoCumprido() {
        UUID metrica = criarMetrica("Ler", "páginas", 20, TODOS_OS_DIAS);

        Map<String, Object> m = porId(doDia(HOJE), metrica);

        assertThat(m).containsEntry("valor", 0).containsEntry("estado", "VAZIO").containsEntry("cumprido", false)
                .containsEntry("xpDoDia", 0);
    }

    @Test
    void doDiaNaoDeveListarPausadoRemovidoNemDiaForaDaAgenda() {
        UUID pausado = criarMetrica("A", "x", 5, TODOS_OS_DIAS);
        jdbc.update("UPDATE habito SET status = 'PAUSADO' WHERE id = ?", pausado);
        UUID removido = criarMetrica("B", "x", 5, TODOS_OS_DIAS);
        jdbc.update("UPDATE habito SET deleted_at = now() WHERE id = ?", removido);
        UUID quarta = criarMetrica("C", "x", 5, List.of("QUARTA"));

        List<Map<String, Object>> itens = doDia(HOJE);

        assertThat(itens).extracting(i -> i.get("id"))
                .doesNotContain(pausado.toString(), removido.toString(), quarta.toString());
    }

    @Test
    void doDiaDePassadoDeveMostrarRegistroDaqueleDiaComMetaGravada() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        inserirDia(id, HOJE.minusDays(2), 25, 15);

        Map<String, Object> m = porId(doDia(HOJE.minusDays(2)), id);

        assertThat(m).containsEntry("valor", 25).containsEntry("metaDiaria", 15).containsEntry("estado", "COMPLETO")
                .containsEntry("superou", true);
    }

    @Test
    void calendarioNaoDeveContarMetricaEmMinutosAlocadosENemListarForaDoIntervalo() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        lancar(id, 5);

        ResponseEntity<Map> r = restTemplate.exchange(
                "/calendario?dataDe=2026-11-23&dataAte=2026-11-24", HttpMethod.GET, autenticado(null), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        List<Map<String, Object>> dias = (List<Map<String, Object>>) r.getBody().get("dias");
        assertThat(dias).hasSize(2);
        for (Map<String, Object> dia : dias) {
            assertThat(dia).containsEntry("minutosAlocados", 0);
            assertThat((List<Map<String, Object>>) dia.get("habitosDoDia")).extracting(h -> h.get("id"))
                    .containsExactly(id.toString());
        }
        Map<String, Object> hojeItem = ((List<Map<String, Object>>) dias.get(1).get("habitosDoDia")).get(0);
        assertThat(hojeItem).containsEntry("valor", 5).containsEntry("tipo", "METRICA");
    }

    // ---------------------------------------------------------------- export e exclusão (4.3)

    @Test
    void exportDeveIncluirTipoUnidadeMetaERegistrosDiarios() {
        UUID id = criarMetrica("Ler", "páginas", 20, TODOS_OS_DIAS);
        inserirDia(id, HOJE.minusDays(1), 10, 20);
        lancar(id, 20);
        criarTempo("Correr", 30, TODOS_OS_DIAS);

        ResponseEntity<Map> r = restTemplate.exchange("/me/export", HttpMethod.GET, autenticado(null), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        List<Map<String, Object>> habitos = (List<Map<String, Object>>) r.getBody().get("habitos");
        Map<String, Object> h = porId(habitos, id);
        assertThat(h).containsEntry("tipo", "METRICA").containsEntry("unidade", "páginas")
                .containsEntry("metaDiaria", 20);
        assertThat(h.get("duracaoMinutos")).isNull();
        assertThat(habitos).filteredOn(x -> "TEMPO".equals(x.get("tipo"))).hasSize(1);
        List<Map<String, Object>> dias = (List<Map<String, Object>>) r.getBody().get("habitoMetricaDias");
        assertThat(dias).hasSize(2);
        assertThat(dias).extracting(d -> d.get("valor")).containsExactlyInAnyOrder(10, 20);
    }

    @Test
    void exportDeUsuarioSemMetricaDeveTrazerListaVaziaENaoVazarDeOutro() {
        UUID outroHabito;
        Usuario outro = novoUsuario();
        outroHabito = criarMetricaPara(outro, "Outro", "x", 5);
        restTemplate.exchange("/habitos/" + outroHabito + "/metrica/lancamentos", HttpMethod.POST,
                autenticado(Map.of("delta", 3), outro.token()), Map.class);

        ResponseEntity<Map> r = restTemplate.exchange("/me/export", HttpMethod.GET, autenticado(null), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat((List<?>) r.getBody().get("habitoMetricaDias")).isEmpty();
    }

    @Test
    void exclusaoDeContaDeveRemoverRegistrosEEventosDeMetricaSemTocarNosDeOutro() {
        UUID id = criarMetrica("Ler", "págs", 20, TODOS_OS_DIAS);
        lancar(id, 10);
        Usuario outro = novoUsuario();
        UUID habitoOutro = criarMetricaPara(outro, "Outro", "x", 5);
        restTemplate.exchange("/habitos/" + habitoOutro + "/metrica/lancamentos", HttpMethod.POST,
                autenticado(Map.of("delta", 3), outro.token()), Map.class);

        ResponseEntity<Map> r = restTemplate.exchange("/me", HttpMethod.DELETE,
                autenticado(Map.of("senhaAtual", SENHA)), Map.class);

        assertThat(r.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM habito_metrica_dia WHERE usuario_id = ?", Long.class,
                usuarioId)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM xp_evento WHERE usuario_id = ?", Long.class,
                usuarioId)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM habito_metrica_dia WHERE usuario_id = ?", Long.class,
                outro.id())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM xp_evento WHERE usuario_id = ?", Long.class,
                outro.id())).isEqualTo(1);
    }

    // ---------------------------------------------------------------- helpers

    private record Usuario(UUID id, String token) {
    }

    private Usuario novoUsuario() {
        String email = "metrica-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                json(Map.of("nome", "Dono Metrica", "email", email, "senha", SENHA)), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                json(Map.of("email", email, "senha", SENHA)), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        UUID id = jdbc.queryForObject("SELECT id FROM usuario WHERE email = ?", UUID.class, email);
        return new Usuario(id, login.getBody().get("accessToken").toString());
    }

    private ResponseEntity<Map> criar(Map<String, Object> body) {
        return restTemplate.exchange("/habitos", HttpMethod.POST, autenticado(body), Map.class);
    }

    private ResponseEntity<Map> patch(UUID id, Map<String, Object> body) {
        return restTemplate.exchange("/habitos/" + id, HttpMethod.PATCH, autenticado(body), Map.class);
    }

    private UUID criarMetrica(String titulo, String unidade, int meta, List<String> dias) {
        return criarMetricaPara(new Usuario(usuarioId, token), titulo, unidade, meta, dias);
    }

    private UUID criarMetricaPara(Usuario u, String titulo, String unidade, int meta) {
        return criarMetricaPara(u, titulo, unidade, meta, TODOS_OS_DIAS);
    }

    private UUID criarMetricaPara(Usuario u, String titulo, String unidade, int meta, List<String> dias) {
        Map<String, Object> body = new HashMap<>();
        body.put("titulo", titulo);
        body.put("tipo", "METRICA");
        body.put("unidade", unidade);
        body.put("metaDiaria", meta);
        body.put("diasSemana", dias);
        ResponseEntity<Map> r = restTemplate.exchange("/habitos", HttpMethod.POST, autenticado(body, u.token()),
                Map.class);
        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(r.getBody().get("id").toString());
    }

    private UUID criarTempo(String titulo, int duracao, List<String> dias) {
        ResponseEntity<Map> r = criar(Map.of("titulo", titulo, "duracaoMinutos", duracao, "diasSemana", dias));
        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(r.getBody().get("id").toString());
    }

    private ResponseEntity<Map> lancar(UUID id, int delta) {
        return restTemplate.exchange("/habitos/" + id + "/metrica/lancamentos", HttpMethod.POST,
                autenticado(Map.of("delta", delta)), Map.class);
    }

    private ResponseEntity<Map> definir(UUID id, int valor) {
        return restTemplate.exchange("/habitos/" + id + "/metrica/dia", HttpMethod.PUT,
                autenticado(Map.of("valor", valor)), Map.class);
    }

    private ResponseEntity<List> historico(UUID id, String query) {
        return restTemplate.exchange("/habitos/" + id + "/metrica/historico" + query, HttpMethod.GET,
                autenticado(null), List.class);
    }

    private List<Map<String, Object>> doDia(LocalDate data) {
        ResponseEntity<List> r = restTemplate.exchange("/habitos/do-dia?data=" + data, HttpMethod.GET,
                autenticado(null), List.class);
        assertThat(r.getStatusCode()).isEqualTo(OK);
        return r.getBody();
    }

    private static Map<String, Object> porId(List<Map<String, Object>> itens, UUID id) {
        return itens.stream().filter(i -> id.toString().equals(i.get("id"))).findFirst().orElseThrow();
    }

    private void inserirDia(UUID habitoId, LocalDate data, int valor, int meta) {
        Timestamp ts = Timestamp.from(AGORA);
        jdbc.update("""
                INSERT INTO habito_metrica_dia (id, usuario_id, habito_id, data, valor, meta_dia, xp, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), usuarioId, habitoId, data, valor, meta,
                valor == 0 ? 0 : Math.max(1, Math.min(valor, meta) * 10 / meta), ts, ts);
    }

    private int valorDoDia(UUID habitoId) {
        return jdbc.queryForObject("SELECT valor FROM habito_metrica_dia WHERE habito_id = ? AND data = ?",
                Integer.class, habitoId, HOJE);
    }

    private int xpTotal() {
        return jdbc.queryForObject("SELECT xp_total FROM usuario WHERE id = ?", Integer.class, usuarioId);
    }

    private long contarEventosMetrica() {
        return jdbc.queryForObject("SELECT count(*) FROM xp_evento WHERE usuario_id = ? AND tipo = 'HABITO_METRICA_DIA'",
                Long.class, usuarioId);
    }

    private long contarHabitos() {
        return jdbc.queryForObject("SELECT count(*) FROM habito WHERE usuario_id = ?", Long.class, usuarioId);
    }

    private HttpEntity<?> autenticado(Object body) {
        return autenticado(body, token);
    }

    private static HttpEntity<?> autenticado(Object body, String bearer) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(bearer);
        return new HttpEntity<>(body, headers);
    }

    private static HttpEntity<?> json(Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }
}
