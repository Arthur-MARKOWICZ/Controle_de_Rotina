package com.controlerotina.objetivo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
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

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class ObjetivoLoteIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;

    private String token;
    private UUID usuarioId;

    @BeforeEach
    void setUp() {
        String email = "lote-" + UUID.randomUUID() + "@email.com";
        token = logar(email);
        usuarioId = jdbc.queryForObject("select id from usuario where email = ?", UUID.class, email);
    }

    @Test
    void deveCriarTresMetasSoComNomesNaOrdemEnviada() {
        ResponseEntity<String> response = lote(List.of(meta("Ler"), meta("Correr"), meta("Poupar")));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(lista(response)).extracting(m -> m.get("titulo")).containsExactly("Ler", "Correr", "Poupar");
        assertThat(lista(response)).extracting(m -> m.get("status")).containsOnly("ATIVO");
        assertThat(metas()).isEqualTo(3);
    }

    @Test
    void deveCriarMetaComPeriodoEAlvoNoIdEnviado() {
        Map<String, Object> meta = meta("Ler 12 livros");
        meta.put("inicio", "2099-01-01");
        meta.put("prazo", "2099-12-31");
        meta.put("alvo", Map.of("valor", 12, "unidade", "livros"));

        Map<String, Object> criada = lista(lote(List.of(meta))).getFirst();

        assertThat(criada).containsEntry("id", meta.get("id"))
                .containsEntry("inicio", "2099-01-01").containsEntry("prazo", "2099-12-31");
        assertThat(alvo(criada)).containsEntry("valor", 12).containsEntry("unidade", "livros")
                .containsEntry("fonte", "MANUAL");
    }

    @Test
    void deveRetornar400QuandoLoteVazioOuComMaisDe20SemCriar() {
        assertProblema(lote(List.of()), BAD_REQUEST, "Lote inválido");
        assertProblema(lote(IntStream.range(0, 21).mapToObj(i -> meta("M" + i)).toList()),
                BAD_REQUEST, "Lote inválido");
        assertProblema(chamar(token, Map.of()), BAD_REQUEST, "Lote inválido");
        assertThat(metas()).isZero();
    }

    @Test
    void deveAceitarExatamente20Metas() {
        ResponseEntity<String> response = lote(IntStream.range(0, 20).mapToObj(i -> meta("M" + i)).toList());

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(metas()).isEqualTo(20);
    }

    @Test
    void deveRetornar400QuandoIdRepetidoNaListaSemCriar() {
        Map<String, Object> primeira = meta("A");
        Map<String, Object> segunda = meta("B");
        segunda.put("id", primeira.get("id"));

        assertProblema(lote(List.of(primeira, segunda)), BAD_REQUEST, "Lote inválido");
        assertThat(metas()).isZero();
    }

    @Test
    void deveDesfazerTudoQuandoATerceiraTemInicioDepoisDoPrazo() {
        Map<String, Object> primeira = comHabitoNovo(meta("A"), habitoTempo("Novo"));
        Map<String, Object> terceira = meta("C");
        terceira.put("inicio", "2099-02-01");
        terceira.put("prazo", "2099-01-01");

        ResponseEntity<String> response = lote(List.of(primeira, meta("B"), terceira));

        assertProblema(response, BAD_REQUEST, "Período inválido");
        assertThat(corpo(response)).containsEntry("indice", 2);
        assertThat(metas()).isZero();
        assertThat(habitos()).isZero();
        assertThat(vinculos()).isZero();
    }

    @Test
    void deveApontarOCampoQuandoNomeEmBrancoSemCriar() {
        ResponseEntity<String> response = lote(List.of(meta("A"), meta("   ")));

        assertProblema(response, BAD_REQUEST, "Dados inválidos");
        assertThat(response.getBody()).contains("metas[1].titulo");
        assertThat(metas()).isZero();
    }

    @Test
    void deveRetornar409ComIndiceQuandoHabitoNovoTemTituloJaUsado() {
        UUID existente = criarHabito(token, habitoTempo("Correr"));

        ResponseEntity<String> response = lote(List.of(
                comHabitoNovo(meta("A"), habitoTempo("Outro")),
                comHabitoNovo(meta("B"), habitoTempo("Correr"))));

        assertProblema(response, CONFLICT, "Hábito já existe");
        assertThat(corpo(response)).containsEntry("indice", 1);
        assertThat(metas()).isZero();
        assertThat(habitos()).isEqualTo(1);
        assertThat(vinculos()).isZero();
        assertThat(existente).isNotNull();
    }

    @Test
    void deveRetornar404ComIndiceQuandoHabitoDeOutraConta() {
        UUID alheio = criarHabito(logar("outro-" + UUID.randomUUID() + "@email.com"), habitoTempo("Dele"));

        ResponseEntity<String> response = lote(List.of(comHabito(meta("A"), alheio)));

        assertProblema(response, NOT_FOUND, "Hábito não encontrado");
        assertThat(corpo(response)).containsEntry("indice", 0);
        assertThat(metas()).isZero();
        assertThat(vinculos()).isZero();
    }

    @Test
    void deveRetornar404QuandoFonteDoAlvoEUmHabitoQueNaoExiste() {
        Map<String, Object> meta = comHabito(meta("A"), UUID.randomUUID());
        meta.put("alvo", somado(10));

        assertProblema(lote(List.of(meta)), NOT_FOUND, "Hábito não encontrado");
        assertThat(metas()).isZero();
    }

    @Test
    void deveVincularHabitoExistenteSemRemoverOsVinculosQueJaTem() {
        UUID habito = criarHabito(token, habitoTempo("Ler"));
        lote(List.of(comHabito(meta("A"), habito)));

        ResponseEntity<String> response = lote(List.of(comHabito(meta("B"), habito), comHabito(meta("C"), habito)));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(vinculos()).isEqualTo(3);
    }

    @Test
    void deveCriarHabitoNovoAtivoEVinculadoIgnorandoObjetivoIds() {
        Map<String, Object> habito = habitoTempo("Correr");
        habito.put("objetivoIds", List.of(UUID.randomUUID().toString()));

        ResponseEntity<String> response = lote(List.of(comHabitoNovo(meta("Correr 500 km"), habito)));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(jdbc.queryForObject("select status from habito where usuario_id = ?", String.class, usuarioId))
                .isEqualTo("ATIVO");
        assertThat(vinculos()).isEqualTo(1);
    }

    @Test
    void deveRetornar400QuandoHabitoExistenteENovoJuntos() {
        UUID habito = criarHabito(token, habitoTempo("Ler"));
        Map<String, Object> meta = comHabitoNovo(comHabito(meta("A"), habito), habitoTempo("Novo"));

        ResponseEntity<String> response = lote(List.of(meta));

        assertProblema(response, BAD_REQUEST, "Lote inválido");
        assertThat(corpo(response)).containsEntry("indice", 0);
        assertThat(metas()).isZero();
        assertThat(habitos()).isEqualTo(1);
    }

    @Test
    void deveNascerComFonteNoHabitoNovoDeMetrica() {
        Map<String, Object> meta = comHabitoNovo(meta("Correr 500 km"), habitoMetrica("Correr", "km"));
        meta.put("alvo", somado(500));

        Map<String, Object> criada = lista(lote(List.of(meta))).getFirst();

        assertThat(alvo(criada)).containsEntry("fonte", "HABITO").containsEntry("unidade", "km");
        assertThat(vinculos()).isEqualTo(1);
    }

    @Test
    void deveRetornar409QuandoFonteEHabitoDeTempoSemCriar() {
        Map<String, Object> meta = comHabitoNovo(meta("A"), habitoTempo("Novo"));
        meta.put("alvo", somado(5));

        assertProblema(lote(List.of(meta)), CONFLICT, "Hábito não é de métrica");
        assertThat(metas()).isZero();
        assertThat(habitos()).isZero();
    }

    @Test
    void deveRetornar400QuandoSomarDoHabitoSemHabito() {
        Map<String, Object> meta = meta("A");
        meta.put("alvo", somado(5));

        ResponseEntity<String> response = lote(List.of(meta));

        assertProblema(response, BAD_REQUEST, "Alvo inválido");
        assertThat(corpo(response)).containsEntry("indice", 0);
        assertThat(metas()).isZero();
    }

    @Test
    void deveResponder200SemDuplicarQuandoRepete() {
        List<Map<String, Object>> corpoLote = List.of(
                comHabitoNovo(meta("A"), habitoTempo("Novo")), meta("B"));
        lote(corpoLote);

        ResponseEntity<String> repetida = lote(corpoLote);

        assertThat(repetida.getStatusCode()).isEqualTo(OK);
        assertThat(lista(repetida)).extracting(m -> m.get("titulo")).containsExactly("A", "B");
        assertThat(metas()).isEqualTo(2);
        assertThat(habitos()).isEqualTo(1);
        assertThat(vinculos()).isEqualTo(1);
    }

    @Test
    void deveCriarUmaVezQuandoOMesmoLoteChegaDuasVezesJunto() {
        for (int rodada = 0; rodada < 4; rodada++) {
            List<Map<String, Object>> corpoLote = List.of(
                    comHabitoNovo(meta("A"), habitoTempo("H" + rodada)), meta("B"));
            CountDownLatch largada = new CountDownLatch(1);
            var primeira = CompletableFuture.supplyAsync(() -> depoisDe(largada, corpoLote));
            var segunda = CompletableFuture.supplyAsync(() -> depoisDe(largada, corpoLote));
            largada.countDown();

            assertThat(List.of(primeira.join().getStatusCode(), segunda.join().getStatusCode()))
                    .containsExactlyInAnyOrder(CREATED, OK);
        }
        assertThat(metas()).isEqualTo(8);
        assertThat(habitos()).isEqualTo(4);
    }

    @Test
    void deveRetornar409QuandoSoParteDosIdsJaExisteSemCriar() {
        Map<String, Object> usada = meta("A");
        lote(List.of(usada));

        assertProblema(lote(List.of(usada, meta("Nova"))), CONFLICT, "Lote em conflito");
        assertThat(metas()).isEqualTo(1);
    }

    @Test
    void deveRetornar409SemExporNemSobrescreverQuandoIdEDeOutraConta() {
        Map<String, Object> minha = meta("Segredo");
        lote(List.of(minha));
        String outro = logar("outro-" + UUID.randomUUID() + "@email.com");
        Map<String, Object> roubo = meta("Invasora");
        roubo.put("id", minha.get("id"));

        ResponseEntity<String> response = chamar(outro, Map.of("metas", List.of(roubo)));

        assertProblema(response, CONFLICT, "Lote em conflito");
        assertThat(response.getBody()).doesNotContain("Segredo");
        assertThat(jdbc.queryForObject("select titulo from objetivo where id = ?::uuid", String.class, minha.get("id")))
                .isEqualTo("Segredo");
    }

    @Test
    void deveRetornar401SemToken() {
        ResponseEntity<String> response = restTemplate.postForEntity("/objetivos/lote", json(Map.of()), String.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    // ---------- helpers ----------

    private ResponseEntity<String> depoisDe(CountDownLatch largada, List<Map<String, Object>> metas) {
        try {
            largada.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        return lote(metas);
    }

    private static Map<String, Object> meta(String titulo) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("id", UUID.randomUUID().toString());
        meta.put("titulo", titulo);
        return meta;
    }

    private static Map<String, Object> comHabito(Map<String, Object> meta, UUID habitoId) {
        meta.put("habitoId", habitoId.toString());
        return meta;
    }

    private static Map<String, Object> comHabitoNovo(Map<String, Object> meta, Map<String, Object> habito) {
        meta.put("habitoNovo", habito);
        return meta;
    }

    private static Map<String, Object> somado(int valor) {
        return Map.of("valor", valor, "somarDoHabito", true);
    }

    private static Map<String, Object> habitoTempo(String titulo) {
        return new HashMap<>(Map.of("titulo", titulo, "duracaoMinutos", 30, "diasSemana", List.of("SEGUNDA", "QUINTA")));
    }

    private static Map<String, Object> habitoMetrica(String titulo, String unidade) {
        return new HashMap<>(Map.of("titulo", titulo, "tipo", "METRICA", "unidade", unidade,
                "metaDiaria", 5, "diasSemana", List.of("SEGUNDA")));
    }

    private String logar(String email) {
        restTemplate.postForEntity("/usuarios",
                json(Map.of("email", email, "senha", "Senha@123", "nome", "Dono")), Map.class);
        return (String) restTemplate.postForEntity("/auth/login",
                json(Map.of("email", email, "senha", "Senha@123")), Map.class).getBody().get("accessToken");
    }

    private UUID criarHabito(String dono, Map<String, Object> habito) {
        ResponseEntity<String> response = post(dono, "/habitos", habito);
        assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(CREATED);
        return UUID.fromString((String) corpo(response).get("id"));
    }

    private ResponseEntity<String> lote(List<Map<String, Object>> metas) {
        return chamar(token, Map.of("metas", metas));
    }

    private ResponseEntity<String> chamar(String dono, Object corpo) {
        return post(dono, "/objetivos/lote", corpo);
    }

    private ResponseEntity<String> post(String dono, String url, Object corpo) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(dono);
        return restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(corpo, headers), String.class);
    }

    private int metas() {
        return contar("objetivo");
    }

    private int habitos() {
        return contar("habito");
    }

    private int contar(String tabela) {
        return jdbc.queryForObject("select count(*) from " + tabela + " where usuario_id = ?", Integer.class, usuarioId);
    }

    private int vinculos() {
        return jdbc.queryForObject(
                "select count(*) from objetivo_habito v join objetivo o on o.id = v.objetivo_id where o.usuario_id = ?",
                Integer.class, usuarioId);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> lista(ResponseEntity<String> response) {
        return (List<Map<String, Object>>) JSON.readValue(response.getBody(), List.class);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> corpo(ResponseEntity<String> response) {
        return JSON.readValue(response.getBody(), Map.class);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> alvo(Map<String, Object> meta) {
        return (Map<String, Object>) meta.get("alvo");
    }

    private static void assertProblema(ResponseEntity<String> response, HttpStatus status, String title) {
        assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
        assertThat(corpo(response)).containsEntry("title", title);
    }

    private static HttpEntity<Object> json(Object corpo) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(corpo, headers);
    }
}
