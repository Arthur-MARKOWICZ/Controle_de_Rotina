package com.controlerotina.calendario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import javax.sql.DataSource;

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
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.entity.SenhaRedefinicaoToken;
import com.controlerotina.auth.repository.SenhaRedefinicaoTokenRepository;
import com.controlerotina.auth.service.TokenOpaco;
import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

/** Feed iCal: gestão da URL secreta e conteúdo de {@code /calendario/feed.ics}. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class IcalFeedIT {

    private static final String SENHA = "Senha@123";
    /** Terça 2026-12-01 23:30 BRT (já 02/12 em UTC): "hoje" em BRT é 01/12. */
    private static final Instant AGORA = Instant.parse("2026-12-02T02:30:00Z");
    private static final LocalDate HOJE = LocalDate.of(2026, 12, 1);
    private static final Instant PRAZO_PASSADO = Instant.parse("2026-11-01T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @TestConfiguration
    static class RelogioConfig {
        @Bean
        @Primary
        Clock relogioFixo() {
            return new Clock() {
                @Override
                public ZoneId getZone() {
                    return ZoneOffset.UTC;
                }

                @Override
                public Clock withZone(ZoneId zone) {
                    return Clock.fixed(AGORA, zone);
                }

                @Override
                public Instant instant() {
                    return AGORA;
                }
            };
        }
    }

    @Autowired
    TestRestTemplate restTemplate;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    DataSource dataSource;
    @Autowired
    SenhaRedefinicaoTokenRepository redefinicaoRepository;
    @Autowired
    TarefaRepository tarefaRepository;
    @Autowired
    HabitoRepository habitoRepository;
    @Autowired
    PlanoRepository planoRepository;
    @Autowired
    BlocoPlanoRepository blocoPlanoRepository;

    private Conta eu;

    @BeforeEach
    void cadastrarELogar() {
        eu = novaConta();
    }

    // ---------------------------------------------------------------- gestão

    @Test
    void primeiraGeracaoDeveDevolverTokenQueAbreOFeedEGuardarSoOHash() {
        String token = gerar(eu);

        assertThat(feed(token).getStatusCode()).isEqualTo(OK);
        assertThat(jdbc.queryForObject("select token_hash from ical_feed where usuario_id = ?", String.class, eu.id()))
                .isEqualTo(TokenOpaco.hash(token))
                .isNotEqualTo(token);
    }

    @Test
    void regenerarDeveInvalidarOTokenAnteriorEManterOHorario() {
        String antigo = gerar(eu);
        configurar(eu, "09:00");

        String novo = gerar(eu);

        assertThat(novo).isNotEqualTo(antigo);
        assertThat(feed(antigo).getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(feed(novo).getStatusCode()).isEqualTo(OK);
        assertThat(status(eu)).containsEntry("inicioDia", "09:00");
        assertThat(contarFeeds(eu)).isEqualTo(1);
    }

    @Test
    void geracoesConcorrentesDevemDeixarUmUnicoTokenValido() throws Exception {
        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<ResponseEntity<Map>>> chamadas = java.util.stream.IntStream.range(0, 2)
                    .mapToObj(i -> pool.submit(() -> {
                        largada.await();
                        return chamar(HttpMethod.POST, eu, null);
                    }))
                    .toList();
            largada.countDown();

            int validos = 0;
            for (Future<ResponseEntity<Map>> chamada : chamadas) {
                ResponseEntity<Map> r = chamada.get(30, TimeUnit.SECONDS);
                assertThat(r.getStatusCode().is5xxServerError()).isFalse();
                if (r.getStatusCode().is2xxSuccessful()
                        && feed(r.getBody().get("token").toString()).getStatusCode() == OK) {
                    validos++;
                }
            }
            assertThat(validos).isEqualTo(1);
            assertThat(contarFeeds(eu)).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void gestaoSemSessaoDeveRetornar401SemGravarNada() {
        for (HttpMethod metodo : List.of(HttpMethod.GET, HttpMethod.POST, HttpMethod.PUT, HttpMethod.DELETE)) {
            ResponseEntity<Map> r = restTemplate.exchange("/calendario/feed", metodo,
                    json(corpoHorario("09:00"), null), Map.class);

            assertThat(r.getStatusCode()).as(metodo.name()).isEqualTo(UNAUTHORIZED);
            assertThat(r.getBody()).containsEntry("title", "Não autorizado");
        }
        assertThat(contarFeeds(eu)).isZero();
    }

    @Test
    void statusSemFeedDeveSerInativo() {
        assertThat(status(eu)).containsEntry("ativo", false);
    }

    @Test
    void statusAtivoNaoDeveExporOTokenNemOHash() {
        String token = gerar(eu);

        ResponseEntity<String> r = restTemplate.exchange("/calendario/feed", HttpMethod.GET,
                json(null, eu.token()), String.class);

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody())
                .contains("\"ativo\":true", "\"criadoEm\":\"2026-12-02T02:30:00Z\"")
                .doesNotContain(token, TokenOpaco.hash(token), "feed.ics");
    }

    @Test
    void deveGravarELimparOHorarioDeInicio() {
        gerar(eu);

        ResponseEntity<Map> gravado = configurar(eu, "09:00");
        assertThat(gravado.getStatusCode()).isEqualTo(OK);
        assertThat(status(eu)).containsEntry("inicioDia", "09:00");

        assertThat(configurar(eu, null).getStatusCode()).isEqualTo(OK);
        assertThat(status(eu).get("inicioDia")).isNull();
    }

    @Test
    void horarioForaDoFormatoDeveRetornar400EManterOAnterior() {
        gerar(eu);
        configurar(eu, "09:00");

        for (String invalido : List.of("9h", "24:00", "09:60", "09:00:30", "")) {
            ResponseEntity<Map> r = configurar(eu, invalido);

            assertThat(r.getStatusCode()).as("'%s'", invalido).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody().get("title")).isNotNull();
        }
        assertThat(status(eu)).containsEntry("inicioDia", "09:00");
    }

    @Test
    void configurarSemFeedDeveRetornar404SemCriarFeed() {
        ResponseEntity<Map> r = configurar(eu, "09:00");

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody()).containsEntry("title", "Feed não encontrado");
        assertThat(contarFeeds(eu)).isZero();
    }

    @Test
    void desativarDeveRetornar204EAUrlPassarAResponder404() {
        String token = gerar(eu);

        ResponseEntity<Map> r = chamar(HttpMethod.DELETE, eu, null);

        assertThat(r.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(feed(token).getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(status(eu)).containsEntry("ativo", false);
    }

    @Test
    void operacoesDeOutroUsuarioNaoDevemAfetarMeuFeed() {
        String meu = gerar(eu);
        configurar(eu, "09:00");
        Conta outro = novaConta();

        assertThat(status(outro)).containsEntry("ativo", false);
        assertThat(configurar(outro, "10:00").getStatusCode()).isEqualTo(NOT_FOUND);
        chamar(HttpMethod.DELETE, outro, null);
        gerar(outro);

        assertThat(feed(meu).getStatusCode()).isEqualTo(OK);
        assertThat(status(eu)).containsEntry("inicioDia", "09:00");
    }

    // ---------------------------------------------------------------- concorrência e senha

    @Test
    void horarioSalvoDuranteRegeneracaoNaoDeveRessuscitarOTokenRevogado() throws Exception {
        String antigo = gerar(eu);
        String novo = TokenOpaco.gerar();

        ResponseEntity<Map> r = comEscritaPendente(
                "update ical_feed set token_hash = '" + TokenOpaco.hash(novo) + "' where usuario_id = ?",
                () -> configurar(eu, "09:00"));

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(feed(antigo).getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(feed(novo).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void horarioSalvoDuranteDesativacaoDeveRetornar404() throws Exception {
        gerar(eu);

        ResponseEntity<Map> r = comEscritaPendente("delete from ical_feed where usuario_id = ?",
                () -> configurar(eu, "09:00"));

        assertThat(r.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(r.getBody()).containsEntry("title", "Feed não encontrado");
        assertThat(contarFeeds(eu)).isZero();
    }

    @Test
    void desativacoesConcorrentesDevemResponder204() throws Exception {
        gerar(eu);

        ResponseEntity<Map> r = comEscritaPendente("delete from ical_feed where usuario_id = ?",
                () -> chamar(HttpMethod.DELETE, eu, null));

        assertThat(r.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(contarFeeds(eu)).isZero();
    }

    @Test
    void trocarASenhaDeveApagarSoOMeuFeed() {
        String meu = gerar(eu);
        String alheio = gerar(novaConta());

        ResponseEntity<Map> r = atualizarMe(Map.of("senhaAtual", SENHA, "novaSenha", "Nova@1234"));

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(feed(meu).getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(contarFeeds(eu)).isZero();
        assertThat(feed(alheio).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void trocaDeSenhaRecusadaOuSoDeNomeNaoDeveApagarOFeed() {
        String token = gerar(eu);

        assertThat(atualizarMe(Map.of("senhaAtual", "Errada@123", "novaSenha", "Nova@1234")).getStatusCode())
                .isEqualTo(UNAUTHORIZED);
        assertThat(atualizarMe(Map.of("senhaAtual", SENHA, "nome", "Outro")).getStatusCode()).isEqualTo(OK);

        assertThat(feed(token).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void redefinirASenhaDeveApagarOFeed() {
        String token = gerar(eu);
        String redefinicao = TokenOpaco.gerar();
        redefinicaoRepository.save(new SenhaRedefinicaoToken(UUID.randomUUID(), eu.id(),
                TokenOpaco.hash(redefinicao), AGORA.plusSeconds(600), AGORA));

        ResponseEntity<Void> r = restTemplate.postForEntity("/auth/senha/redefinir",
                json(Map.of("token", redefinicao, "novaSenha", "Nova@1234"), null), Void.class);

        assertThat(r.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(feed(token).getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(contarFeeds(eu)).isZero();
    }

    // ---------------------------------------------------------------- acesso ao .ics

    @Test
    void feedSemSessaoDeveResponderTextCalendarSemCacheCompartilhado() {
        ResponseEntity<String> r = feed(gerar(eu));

        assertThat(r.getStatusCode()).isEqualTo(OK);
        MediaType tipo = r.getHeaders().getContentType();
        assertThat(tipo.getType() + "/" + tipo.getSubtype()).isEqualTo("text/calendar");
        assertThat(tipo.getCharset()).isEqualTo(StandardCharsets.UTF_8);
        assertThat(r.getHeaders().getCacheControl()).containsAnyOf("no-store", "private").doesNotContain("public");
        assertThat(r.getBody()).startsWith("BEGIN:VCALENDAR\r\n").endsWith("END:VCALENDAR\r\n");
    }

    @Test
    void headComTokenValidoDeveResponder200SemSessao() {
        String token = gerar(eu);

        ResponseEntity<Void> r = restTemplate.exchange("/calendario/feed.ics?token={t}", HttpMethod.HEAD,
                HttpEntity.EMPTY, Void.class, token);

        assertThat(r.getStatusCode()).isEqualTo(OK);
    }

    @Test
    void tokenAusenteVazioOuDesconhecidoDeveRetornar404() {
        String token = gerar(eu);

        for (String url : List.of(
                "/calendario/feed.ics",
                "/calendario/feed.ics?token=",
                "/calendario/feed.ics?token=" + TokenOpaco.gerar(),
                "/calendario/feed.ics?token=" + TokenOpaco.hash(token))) {
            ResponseEntity<String> r = restTemplate.getForEntity(url, String.class);

            assertThat(r.getStatusCode()).as(url).isEqualTo(NOT_FOUND);
            assertThat(r.getBody()).contains("Feed não encontrado").doesNotContain("VCALENDAR");
        }
    }

    @Test
    void escritaNaRotaDoFeedSemSessaoDeveRetornar401() {
        String token = gerar(eu);

        ResponseEntity<String> r = restTemplate.exchange("/calendario/feed.ics?token={t}", HttpMethod.DELETE,
                HttpEntity.EMPTY, String.class, token);

        assertThat(r.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(feed(token).getStatusCode()).isEqualTo(OK);
    }

    @Test
    void contaExcluidaDeveRetornar404ERemoverOFeed() {
        String token = gerar(eu);

        ResponseEntity<Map> exclusao = restTemplate.exchange("/me", HttpMethod.DELETE,
                json(Map.of("senhaAtual", SENHA), eu.token()), Map.class);

        assertThat(exclusao.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(feed(token).getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(contarFeeds(eu)).isZero();
    }

    @Test
    void feedNaoDeveTrazerEventosDeOutroUsuario() {
        Conta outro = novaConta();
        bloco(plano(eu, HOJE, 1, StatusPlano.APROVADO), tarefa(eu, "Minha", PRAZO_PASSADO), 30, 1);
        bloco(plano(outro, HOJE, 1, StatusPlano.APROVADO), tarefa(outro, "Alheia", PRAZO_PASSADO), 30, 1);
        tarefa(outro, "Prazo alheio", AGORA);

        String ics = ics(gerar(eu));

        assertThat(ics).contains("SUMMARY:Minha (30 min)").doesNotContain("Alheia", "Prazo alheio");
    }

    // ---------------------------------------------------------------- conteúdo

    @Test
    void semPlanosNemPrazosFuturosDeveResponderVcalendarSemEventos() {
        tarefa(eu, "Vencida", PRAZO_PASSADO);
        bloco(plano(eu, HOJE, 1, StatusPlano.RASCUNHO), tarefa(eu, "Rascunho", PRAZO_PASSADO), 30, 1);

        assertThat(ics(gerar(eu))).contains("BEGIN:VCALENDAR").doesNotContain("VEVENT");
    }

    @Test
    void deveTrazerSoAMaiorVersaoAprovadaDeHojeEmDiante() {
        bloco(plano(eu, HOJE.minusDays(1), 1, StatusPlano.APROVADO), tarefa(eu, "Ontem", PRAZO_PASSADO), 30, 1);
        bloco(plano(eu, HOJE, 1, StatusPlano.APROVADO), tarefa(eu, "Versão antiga", PRAZO_PASSADO), 30, 1);
        UUID vigente = bloco(plano(eu, HOJE, 2, StatusPlano.APROVADO), tarefa(eu, "Vigente", PRAZO_PASSADO), 45, 1);
        bloco(plano(eu, HOJE, 3, StatusPlano.RASCUNHO), tarefa(eu, "Rascunho", PRAZO_PASSADO), 30, 1);
        bloco(plano(eu, HOJE, 4, StatusPlano.DESCARTADO), tarefa(eu, "Descartado", PRAZO_PASSADO), 30, 1);
        // além dos 31 dias de GET /calendario: o feed não tem limite futuro
        bloco(plano(eu, HOJE.plusDays(60), 1, StatusPlano.APROVADO), tarefa(eu, "Futuro", PRAZO_PASSADO), 30, 1);

        String ics = ics(gerar(eu));

        assertThat(ics)
                .contains("SUMMARY:Vigente (45 min)", "DTSTART;VALUE=DATE:20261201")
                .contains("UID:bloco-" + vigente + "@controle-rotina")
                .contains("SUMMARY:Futuro (30 min)", "DTSTART;VALUE=DATE:20270130")
                .doesNotContain("Ontem", "Versão antiga", "Rascunho", "Descartado", "20261130");
    }

    @Test
    void comHorarioDeveEmpilharTarefaEHabitoNaOrdemDoPlano() {
        UUID planoId = plano(eu, HOJE, 1, StatusPlano.APROVADO);
        UUID habitoId = UUID.randomUUID();
        habitoRepository.save(new Habito(habitoId, eu.id(), "Meditar", null, 30, Set.of(DiaSemana.TERCA), null,
                StatusHabito.ATIVO, 0, 0, AGORA, AGORA));
        // salvo fora de ordem de propósito
        blocoPlanoRepository.save(new BlocoPlano(UUID.randomUUID(), planoId, null, habitoId, 30, 2, AGORA, AGORA));
        bloco(planoId, tarefa(eu, "Estudar", PRAZO_PASSADO), 45, 1);
        String token = gerar(eu);
        configurar(eu, "09:00");

        assertThat(ics(token)).containsSubsequence(
                "DTSTART:20261201T120000Z", "DTEND:20261201T124500Z", "SUMMARY:Estudar",
                "DTSTART:20261201T124500Z", "DTEND:20261201T131500Z", "SUMMARY:Meditar");
    }

    @Test
    void blocoComHorarioDeveSairNoHorarioDeleEOForaDaJanelaNaoDeveSair() {
        UUID planoId = plano(eu, HOJE, 1, StatusPlano.APROVADO);
        UUID comHora = bloco(planoId, tarefa(eu, "Estudar", PRAZO_PASSADO), 60, 1);
        UUID fora = bloco(planoId, tarefa(eu, "Sem espaço", PRAZO_PASSADO), 90, 2);
        jdbc.update("update bloco_plano set hora_inicio = '19:00' where id = ?", comHora);
        jdbc.update("update bloco_plano set fora_janela = true where id = ?", fora);
        String token = gerar(eu);
        configurar(eu, "09:00");

        assertThat(ics(token))
                .contains("DTSTART:20261201T220000Z", "DTEND:20261201T230000Z", "SUMMARY:Estudar")
                .doesNotContain("Sem espaço", fora.toString());
    }

    @Test
    void blocoDeHabitoSemHorarioDeveUsarOTituloDoHabito() {
        UUID habitoId = UUID.randomUUID();
        habitoRepository.save(new Habito(habitoId, eu.id(), "Meditar", null, 15, Set.of(DiaSemana.TERCA), null,
                StatusHabito.ATIVO, 0, 0, AGORA, AGORA));
        blocoPlanoRepository.save(new BlocoPlano(UUID.randomUUID(), plano(eu, HOJE, 1, StatusPlano.APROVADO),
                null, habitoId, 15, 1, AGORA, AGORA));

        assertThat(ics(gerar(eu))).contains("SUMMARY:Meditar (15 min)");
    }

    @Test
    void prazoAs2330BrtDeveComecarNoDiaSeguinteEmUtcEDurar15Minutos() {
        UUID id = tarefa(eu, "Entregar", AGORA);

        String ics = ics(gerar(eu));

        assertThat(ics)
                .contains("UID:prazo-" + id + "@controle-rotina")
                .contains("DTSTART:20261202T023000Z", "DTEND:20261202T024500Z");
    }

    @Test
    void prazosDevemComecarNaMeiaNoiteBrtDeHoje() {
        tarefa(eu, "Ontem 23h59", Instant.parse("2026-12-01T02:59:59Z"));
        tarefa(eu, "Hoje 00h00", Instant.parse("2026-12-01T03:00:00Z"));

        assertThat(ics(gerar(eu))).contains("Hoje 00h00").doesNotContain("Ontem 23h59");
    }

    @Test
    void prazoDeTarefaFinalizadaOuExcluidaNaoDeveAparecer() {
        Instant futuro = AGORA.plusSeconds(86_400);
        salvarTarefa(eu, "Feita", futuro, StatusTarefa.FINALIZADA);
        Tarefa excluida = salvarTarefa(eu, "Apagada", futuro, StatusTarefa.PENDENTE);
        excluida.softDelete(AGORA);
        tarefaRepository.save(excluida);

        assertThat(ics(gerar(eu))).doesNotContain("VEVENT", "Feita", "Apagada");
    }

    @Test
    void tituloComCaracteresEspeciaisNaoDeveQuebrarOFormato() {
        tarefa(eu, "Revisão, parte 1; pasta C:\\docs\nBEGIN:VEVENT " + "ação ".repeat(10) + "fim", AGORA);

        String ics = ics(gerar(eu));

        assertThat(ics.split("\r\n")).allSatisfy(
                linha -> assertThat(linha.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75));
        assertThat(ics.split("\r\nBEGIN:VEVENT\r\n", -1)).hasSize(2);
        assertThat(ics.replace("\r\n ", ""))
                .contains("Revisão\\, parte 1\\; pasta C:\\\\docs\\nBEGIN:VEVENT ação");
    }

    // ---------------------------------------------------------------- helpers

    private record Conta(UUID id, String token) {
    }

    private Conta novaConta() {
        String email = "ical-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                json(Map.of("nome", "Ical", "email", email, "senha", SENHA), null), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                json(Map.of("email", email, "senha", SENHA), null), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        return new Conta(
                jdbc.queryForObject("select id from usuario where email = ?", UUID.class, email),
                login.getBody().get("accessToken").toString());
    }

    private ResponseEntity<Map> chamar(HttpMethod metodo, Conta conta, Object corpo) {
        return restTemplate.exchange("/calendario/feed", metodo, json(corpo, conta.token()), Map.class);
    }

    private ResponseEntity<Map> atualizarMe(Map<String, String> corpo) {
        return restTemplate.exchange("/me", HttpMethod.PUT, json(corpo, eu.token()), Map.class);
    }

    /** Segura a escrita sem commit, espera a requisição travar no lock da linha e só então commita. */
    private ResponseEntity<Map> comEscritaPendente(String sql, Supplier<ResponseEntity<Map>> requisicao)
            throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (Connection outra = dataSource.getConnection()) {
            outra.setAutoCommit(false);
            try (PreparedStatement escrita = outra.prepareStatement(sql)) {
                escrita.setObject(1, eu.id());
                escrita.executeUpdate();
            }
            Future<ResponseEntity<Map>> resposta = pool.submit(requisicao::get);
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (jdbc.queryForObject("select count(*) from pg_stat_activity where wait_event_type = 'Lock'",
                    Integer.class) == 0) {
                assertThat(System.nanoTime()).as("requisição não travou no lock").isLessThan(limite);
                Thread.sleep(20);
            }
            outra.commit();
            return resposta.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    private String gerar(Conta conta) {
        ResponseEntity<Map> r = chamar(HttpMethod.POST, conta, null);
        assertThat(r.getStatusCode().is2xxSuccessful()).isTrue();
        return r.getBody().get("token").toString();
    }

    private Map<String, Object> status(Conta conta) {
        ResponseEntity<Map> r = chamar(HttpMethod.GET, conta, null);
        assertThat(r.getStatusCode()).isEqualTo(OK);
        return r.getBody();
    }

    private ResponseEntity<Map> configurar(Conta conta, String inicioDia) {
        return chamar(HttpMethod.PUT, conta, corpoHorario(inicioDia));
    }

    private static Map<String, Object> corpoHorario(String inicioDia) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("inicioDia", inicioDia);
        return corpo;
    }

    private ResponseEntity<String> feed(String token) {
        return restTemplate.getForEntity("/calendario/feed.ics?token={t}", String.class, token);
    }

    private String ics(String token) {
        ResponseEntity<String> r = feed(token);
        assertThat(r.getStatusCode()).isEqualTo(OK);
        return r.getBody();
    }

    private int contarFeeds(Conta conta) {
        return jdbc.queryForObject("select count(*) from ical_feed where usuario_id = ?", Integer.class, conta.id());
    }

    private Tarefa salvarTarefa(Conta conta, String titulo, Instant prazo, StatusTarefa status) {
        return tarefaRepository.save(new Tarefa(UUID.randomUUID(), conta.id(), titulo, "d", Prioridade.MEDIA,
                prazo, status, 60, AGORA, AGORA));
    }

    private UUID tarefa(Conta conta, String titulo, Instant prazo) {
        return salvarTarefa(conta, titulo, prazo, StatusTarefa.PENDENTE).getId();
    }

    private UUID plano(Conta conta, LocalDate data, int versao, StatusPlano status) {
        UUID id = UUID.randomUUID();
        planoRepository.save(new Plano(id, conta.id(), data, versao, status,
                false, null, null, AGORA, AGORA, AGORA));
        return id;
    }

    private UUID bloco(UUID planoId, UUID tarefaId, int minutos, int ordem) {
        UUID id = UUID.randomUUID();
        blocoPlanoRepository.save(new BlocoPlano(id, planoId, tarefaId, minutos, ordem, AGORA, AGORA));
        return id;
    }

    private static HttpEntity<Object> json(Object corpo, String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (accessToken != null) {
            headers.setBearerAuth(accessToken);
        }
        return new HttpEntity<>(corpo, headers);
    }
}
