package com.controlerotina.objetivo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class ObjetivoLancamentoIT {

    /** 10/03/2027 23:30 em BRT, já 11/03 em UTC. */
    private static final Instant AGORA = Instant.parse("2027-03-11T02:30:00Z");
    private static final String HOJE = "2027-03-10";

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

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired Relogio relogio;

    private String token;
    private String email;
    private String ultimoEmail;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        token = logar();
        email = ultimoEmail;
    }

    @Test
    void deveLancarUmLivroESubirOAvanco() {
        UUID meta = metaComAlvo(token);
        lancar(meta, UUID.randomUUID(), HOJE, 4);
        UUID id = UUID.randomUUID();

        ResponseEntity<Map> response = lancar(meta, id, HOJE, 1);

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody()).containsEntry("id", id.toString()).containsEntry("data", HOJE)
                .containsEntry("valor", 1).containsEntry("foraDoPeriodo", false);
        assertThat(avanco(meta)).isEqualTo(5);
    }

    @Test
    void deveRetornar400QuandoValorInvalidoSemSalvar() {
        UUID meta = metaComAlvo(token);

        for (Object valor : new Object[] {0, -2, 10_000_001, 1.5, "1"}) {
            assertProblema(lancar(meta, UUID.randomUUID(), HOJE, valor), BAD_REQUEST, "Valor inválido");
        }
        assertThat(linhas(meta)).isZero();
    }

    @Test
    void deveRetornar400QuandoDataFuturaPertoDaMeiaNoiteBrtOuAusente() {
        UUID meta = metaComAlvo(token);

        assertProblema(lancar(meta, UUID.randomUUID(), "2027-03-11", 1), BAD_REQUEST, "Data inválida");
        assertProblema(lancar(meta, UUID.randomUUID(), null, 1), BAD_REQUEST, "Data inválida");
        assertThat(linhas(meta)).isZero();
    }

    @Test
    void deveRespeitarInicioEPrazoNaData() {
        UUID meta = metaComAlvo(token);
        ok(chamar(token, HttpMethod.PATCH, "/objetivos/" + meta, Map.of("inicio", "2027-02-01")));

        assertProblema(lancar(meta, UUID.randomUUID(), "2027-01-31", 1), BAD_REQUEST, "Data inválida");
        assertThat(lancar(meta, UUID.randomUUID(), "2027-02-01", 1).getStatusCode()).isEqualTo(CREATED);
    }

    @Test
    void deveAceitarLancamentoAtrasadoDentroDoPrazoERecusarDepoisDele() {
        UUID meta = metaComAlvo(token);
        ok(chamar(token, HttpMethod.PATCH, "/objetivos/" + meta, Map.of("prazo", "2027-12-31")));
        relogio.agora = Instant.parse("2028-01-02T15:00:00Z");
        token = login(email);

        assertProblema(lancar(meta, UUID.randomUUID(), "2028-01-01", 1), BAD_REQUEST, "Data inválida");
        assertThat(lancar(meta, UUID.randomUUID(), "2027-12-30", 1).getStatusCode()).isEqualTo(CREATED);
        assertThat(avanco(meta)).isEqualTo(1);
    }

    @Test
    void deveRetornar409QuandoMetaSemAlvoSemSalvar() {
        UUID meta = criar(token, Map.of("titulo", "Sem alvo"));

        assertProblema(lancar(meta, UUID.randomUUID(), HOJE, 1), CONFLICT, "Meta sem alvo");
        assertThat(linhas(meta)).isZero();
    }

    @Test
    void deveRetornar404EmTodasAsOperacoesNaMetaDeOutroUsuario() {
        String outro = logar();
        UUID meta = metaComAlvo(outro);
        UUID id = UUID.randomUUID();
        ok(chamar(outro, HttpMethod.POST, caminho(meta), corpo(id, HOJE, 2)));

        assertProblema(lancar(meta, UUID.randomUUID(), HOJE, 1), NOT_FOUND, "Meta não encontrada");
        assertProblema(chamar(token, HttpMethod.GET, caminho(meta), null), NOT_FOUND, "Meta não encontrada");
        assertProblema(chamar(token, HttpMethod.PATCH, caminho(meta) + "/" + id, Map.of("valor", 9)),
                NOT_FOUND, "Meta não encontrada");
        assertProblema(chamar(token, HttpMethod.DELETE, caminho(meta) + "/" + id, null),
                NOT_FOUND, "Meta não encontrada");
        assertThat(valorNoBanco(id)).isEqualTo(2);
        assertThat(linhas(meta)).isEqualTo(1);
    }

    @Test
    void deveRetornar401SemToken() {
        ResponseEntity<Map> response = restTemplate.exchange(
                caminho(UUID.randomUUID()), HttpMethod.GET, HttpEntity.EMPTY, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void deveResponder200ComOGravadoQuandoRepeteACriacaoMesmoDepoisDeCorrigir() {
        UUID meta = metaComAlvo(token);
        UUID id = UUID.randomUUID();
        lancar(meta, id, HOJE, 1);

        ResponseEntity<Map> repetida = lancar(meta, id, HOJE, 1);
        ok(chamar(token, HttpMethod.PATCH, caminho(meta) + "/" + id, Map.of("valor", 3)));
        ResponseEntity<Map> depoisDaCorrecao = lancar(meta, id, HOJE, 1);

        assertThat(repetida.getStatusCode()).isEqualTo(OK);
        assertThat(repetida.getBody()).containsEntry("valor", 1);
        assertThat(depoisDaCorrecao.getStatusCode()).isEqualTo(OK);
        assertThat(depoisDaCorrecao.getBody()).containsEntry("valor", 3);
        assertThat(linhas(meta)).isEqualTo(1);
        assertThat(avanco(meta)).isEqualTo(3);
    }

    @Test
    void deveCriarUmSoQuandoDuasRequisicoesIguaisChegamJuntas() {
        UUID meta = metaComAlvo(token);
        for (int rodada = 0; rodada < 5; rodada++) {
            UUID id = UUID.randomUUID();
            CountDownLatch largada = new CountDownLatch(1);
            var primeira = CompletableFuture.supplyAsync(() -> depoisDe(largada, meta, id));
            var segunda = CompletableFuture.supplyAsync(() -> depoisDe(largada, meta, id));
            largada.countDown();

            assertThat(List.of(primeira.join().getStatusCode(), segunda.join().getStatusCode()))
                    .containsExactlyInAnyOrder(CREATED, OK);
        }
        assertThat(linhas(meta)).isEqualTo(5);
    }

    @Test
    void deveRetornar409QuandoIdJaUsadoEmOutraMetaOuContaSemSobrescrever() {
        UUID meta = metaComAlvo(token);
        UUID outraMeta = metaComAlvo(token);
        UUID id = UUID.randomUUID();
        lancar(meta, id, HOJE, 2);
        String outro = logar();
        UUID metaDoOutro = metaComAlvo(outro);

        ResponseEntity<Map> outraMinha = lancar(outraMeta, id, HOJE, 7);
        ResponseEntity<Map> deOutraConta = chamar(outro, HttpMethod.POST, caminho(metaDoOutro), corpo(id, HOJE, 9));

        assertProblema(outraMinha, CONFLICT, "Lançamento já existe");
        assertProblema(deOutraConta, CONFLICT, "Lançamento já existe");
        assertThat(deOutraConta.getBody()).doesNotContainKeys("valor", "data");
        assertThat(valorNoBanco(id)).isEqualTo(2);
        assertThat(linhas(meta)).isEqualTo(1);
        assertThat(linhas(outraMeta)).isZero();
        assertThat(linhas(metaDoOutro)).isZero();
    }

    @Test
    void deveCorrigirValorEDataERecusarCorrecaoInvalidaSemAlterar() {
        UUID meta = metaComAlvo(token);
        UUID id = UUID.randomUUID();
        lancar(meta, id, HOJE, 2);
        lancar(meta, UUID.randomUUID(), HOJE, 3);

        ResponseEntity<Map> valor = chamar(token, HttpMethod.PATCH, caminho(meta) + "/" + id, Map.of("valor", 1));
        ResponseEntity<Map> data = chamar(token, HttpMethod.PATCH, caminho(meta) + "/" + id,
                Map.of("data", "2027-03-01"));

        assertThat(valor.getStatusCode()).isEqualTo(OK);
        assertThat(data.getBody()).containsEntry("data", "2027-03-01").containsEntry("valor", 1);
        assertThat(avanco(meta)).isEqualTo(4);
        assertProblema(chamar(token, HttpMethod.PATCH, caminho(meta) + "/" + id, Map.of("valor", 0)),
                BAD_REQUEST, "Valor inválido");
        assertProblema(chamar(token, HttpMethod.PATCH, caminho(meta) + "/" + id,
                        Map.of("data", "2027-03-11", "valor", 8)),
                BAD_REQUEST, "Data inválida");
        assertThat(valorNoBanco(id)).isEqualTo(1);
    }

    @Test
    void deveRemoverERetornar404NaSegundaRemocao() {
        UUID meta = metaComAlvo(token);
        UUID id = UUID.randomUUID();
        lancar(meta, id, HOJE, 2);
        lancar(meta, UUID.randomUUID(), HOJE, 3);

        ResponseEntity<Map> primeira = chamar(token, HttpMethod.DELETE, caminho(meta) + "/" + id, null);
        ResponseEntity<Map> segunda = chamar(token, HttpMethod.DELETE, caminho(meta) + "/" + id, null);

        assertThat(primeira.getStatusCode()).isEqualTo(NO_CONTENT);
        assertProblema(segunda, NOT_FOUND, "Lançamento não encontrado");
        assertThat(avanco(meta)).isEqualTo(3);
    }

    @Test
    void deveRetornar404ParaLancamentoDeOutraMeta() {
        UUID meta = metaComAlvo(token);
        UUID outraMeta = metaComAlvo(token);
        UUID id = UUID.randomUUID();
        lancar(meta, id, HOJE, 2);

        assertProblema(chamar(token, HttpMethod.PATCH, caminho(outraMeta) + "/" + id, Map.of("valor", 9)),
                NOT_FOUND, "Lançamento não encontrado");
        assertProblema(chamar(token, HttpMethod.DELETE, caminho(outraMeta) + "/" + id, null),
                NOT_FOUND, "Lançamento não encontrado");
        assertThat(valorNoBanco(id)).isEqualTo(2);
    }

    @Test
    void deveListarVazioDepoisDoMaisRecenteAoMaisAntigoEmPaginas() {
        UUID meta = metaComAlvo(token);
        ResponseEntity<Map> vazia = chamar(token, HttpMethod.GET, caminho(meta), null);
        lancar(meta, UUID.randomUUID(), "2027-01-05", 1);
        lancar(meta, UUID.randomUUID(), "2027-03-05", 2);
        relogio.agora = AGORA.plusSeconds(1);
        lancar(meta, UUID.randomUUID(), "2027-03-05", 3);

        ResponseEntity<Map> primeira = chamar(token, HttpMethod.GET, caminho(meta) + "?size=2", null);
        ResponseEntity<Map> segunda = chamar(token, HttpMethod.GET, caminho(meta) + "?size=2&page=1", null);

        assertThat(vazia.getStatusCode()).isEqualTo(OK);
        assertThat(conteudo(vazia)).isEmpty();
        assertThat(conteudo(primeira)).extracting(l -> l.get("valor")).containsExactly(3, 2);
        assertThat(conteudo(segunda)).extracting(l -> l.get("valor")).containsExactly(1);
    }

    @Test
    void deveMarcarForaDoPeriodoEDescontarDoAvancoQuandoOInicioMuda() {
        UUID meta = metaComAlvo(token);
        lancar(meta, UUID.randomUUID(), "2027-01-10", 2);
        lancar(meta, UUID.randomUUID(), HOJE, 3);

        ok(chamar(token, HttpMethod.PATCH, "/objetivos/" + meta, Map.of("inicio", "2027-02-01")));

        assertThat(avanco(meta)).isEqualTo(3);
        assertThat(conteudo(chamar(token, HttpMethod.GET, caminho(meta), null)))
                .extracting(l -> l.get("foraDoPeriodo")).containsExactly(false, true);
    }

    @Test
    void deveRecusarEscritaEmMetaEncerradaSemAlterarEVoltarAAceitarAoReabrir() {
        for (String acao : new String[] {"concluir", "arquivar"}) {
            UUID meta = metaComAlvo(token);
            UUID id = UUID.randomUUID();
            lancar(meta, id, HOJE, 2);
            ok(chamar(token, HttpMethod.POST, "/objetivos/" + meta + "/" + acao, null));

            assertProblema(lancar(meta, UUID.randomUUID(), HOJE, 1), CONFLICT, "Meta não está ativa");
            assertProblema(chamar(token, HttpMethod.PATCH, caminho(meta) + "/" + id, Map.of("valor", 9)),
                    CONFLICT, "Meta não está ativa");
            assertProblema(chamar(token, HttpMethod.DELETE, caminho(meta) + "/" + id, null),
                    CONFLICT, "Meta não está ativa");
            assertThat(lancar(meta, id, HOJE, 2).getStatusCode()).isEqualTo(OK);
            assertThat(conteudo(chamar(token, HttpMethod.GET, caminho(meta), null))).hasSize(1);
            assertThat(avanco(meta)).isEqualTo(2);

            ok(chamar(token, HttpMethod.POST, "/objetivos/" + meta + "/reabrir", null));
            assertThat(lancar(meta, UUID.randomUUID(), HOJE, 1).getStatusCode()).isEqualTo(CREATED);
        }
    }

    @Test
    void naoDeveConcluirAMetaAoPassarDoAlvo() {
        UUID meta = metaComAlvo(token);

        lancar(meta, UUID.randomUUID(), HOJE, 13);

        Map<String, Object> corpo = meta(meta);
        assertThat(corpo).containsEntry("status", "ATIVO");
        assertThat((Map<String, Object>) corpo.get("alvo")).containsEntry("avanco", 13).containsEntry("percentual", 100);
    }

    @Test
    void deveGuardarLancamentosAoRemoverOAlvoEContarDeNovoAoRecolocar() {
        UUID meta = metaComAlvo(token);
        UUID id = UUID.randomUUID();
        lancar(meta, id, HOJE, 5);
        Map<String, Object> semAlvo = new HashMap<>();
        semAlvo.put("alvo", null);
        ok(chamar(token, HttpMethod.PATCH, "/objetivos/" + meta, semAlvo));

        assertProblema(chamar(token, HttpMethod.DELETE, caminho(meta) + "/" + id, null), CONFLICT, "Meta sem alvo");
        assertProblema(chamar(token, HttpMethod.PATCH, caminho(meta) + "/" + id, Map.of("valor", 1)),
                CONFLICT, "Meta sem alvo");
        assertThat(linhas(meta)).isEqualTo(1);
        ok(chamar(token, HttpMethod.PATCH, "/objetivos/" + meta,
                Map.of("alvo", Map.of("valor", 20, "unidade", "livros"))));
        assertThat(avanco(meta)).isEqualTo(5);
    }

    // ---------- helpers ----------

    private ResponseEntity<Map> depoisDe(CountDownLatch largada, UUID meta, UUID id) {
        try {
            largada.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        return lancar(meta, id, HOJE, 1);
    }

    private String logar() {
        String email = "lanc-" + UUID.randomUUID() + "@email.com";
        ultimoEmail = email;
        restTemplate.postForEntity("/usuarios",
                json(Map.of("email", email, "senha", "Senha@123", "nome", "Dono")), Map.class);
        return login(email);
    }

    private String login(String email) {
        return (String) restTemplate.postForEntity("/auth/login",
                json(Map.of("email", email, "senha", "Senha@123")), Map.class).getBody().get("accessToken");
    }

    private UUID criar(String dono, Map<String, Object> corpo) {
        ResponseEntity<Map> response = chamar(dono, HttpMethod.POST, "/objetivos", corpo);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString((String) response.getBody().get("id"));
    }

    private UUID metaComAlvo(String dono) {
        return criar(dono, Map.of("titulo", "Ler", "alvo", Map.of("valor", 12, "unidade", "livros")));
    }

    private static String caminho(UUID meta) {
        return "/objetivos/" + meta + "/lancamentos";
    }

    private static Map<String, Object> corpo(UUID id, String data, Object valor) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("id", id.toString());
        corpo.put("data", data);
        corpo.put("valor", valor);
        return corpo;
    }

    private ResponseEntity<Map> lancar(UUID meta, UUID id, String data, Object valor) {
        return chamar(token, HttpMethod.POST, caminho(meta), corpo(id, data, valor));
    }

    private Map<String, Object> meta(UUID id) {
        return chamar(token, HttpMethod.GET, "/objetivos/" + id, null).getBody();
    }

    private int avanco(UUID meta) {
        return ((Number) ((Map<?, ?>) meta(meta).get("alvo")).get("avanco")).intValue();
    }

    private int linhas(UUID meta) {
        return jdbc.queryForObject("select count(*) from objetivo_lancamento where objetivo_id = ?", Integer.class, meta);
    }

    private int valorNoBanco(UUID id) {
        return jdbc.queryForObject("select valor from objetivo_lancamento where id = ?", Integer.class, id);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> conteudo(ResponseEntity<Map> response) {
        return (List<Map<String, Object>>) response.getBody().get("content");
    }

    private static void ok(ResponseEntity<Map> response) {
        assertThat(response.getStatusCode().is2xxSuccessful()).as("%s", response.getBody()).isTrue();
    }

    private static void assertProblema(ResponseEntity<Map> response, HttpStatus status, String title) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getBody()).containsEntry("title", title);
    }

    private ResponseEntity<Map> chamar(String dono, HttpMethod metodo, String url, Object corpo) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(dono);
        return restTemplate.exchange(url, metodo, new HttpEntity<>(corpo, headers), Map.class);
    }

    private static HttpEntity<Object> json(Object corpo) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(corpo, headers);
    }
}
