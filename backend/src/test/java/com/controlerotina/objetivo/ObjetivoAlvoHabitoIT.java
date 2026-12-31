package com.controlerotina.objetivo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
class ObjetivoAlvoHabitoIT {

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
    private String ultimoEmail;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        token = logar();
    }

    @Test
    void deveSomarValoresAnterioresAoVinculoDesdeOInicio() {
        UUID habito = habitoMetrica(token, "Correr", "km");
        valor(habito, "2027-01-05", 8);
        valor(habito, "2027-01-12", 6);

        ResponseEntity<Map> response = chamar(token, HttpMethod.POST, "/objetivos", Map.of(
                "titulo", "Correr 500 km", "inicio", "2027-01-01", "prazo", "2027-12-31",
                "alvo", Map.of("valor", 500, "habitoId", habito.toString())));

        assertThat(response.getStatusCode()).as("%s", response.getBody()).isEqualTo(CREATED);
        assertThat(alvo(response.getBody()))
                .containsEntry("fonte", "HABITO").containsEntry("unidade", "km")
                .containsEntry("habitoId", habito.toString()).containsEntry("habitoTitulo", "Correr")
                .containsEntry("habitoExcluido", false).containsEntry("avanco", 14).containsEntry("percentual", 2);
        // 69 de 365 dias: esperado 94.
        assertThat((Map<?, ?>) alvo(response.getBody()).get("ritmo"))
                .isEqualTo(Map.of("esperado", 94, "situacao", "ATRASADA"));
        assertThat(vinculos(habito)).isEqualTo(1);
    }

    @Test
    void deveContarDesdeOVinculoSemInicioERefletirCorrecaoDoDia() {
        UUID habito = habitoMetrica(token, "Correr", "km");
        valor(habito, "2027-01-05", 8);
        UUID meta = criar(token, Map.of("titulo", "Correr"));
        ok(chamar(token, HttpMethod.PATCH, "/objetivos/" + meta,
                Map.of("alvo", Map.of("valor", 500, "habitoId", habito.toString()))));
        jdbc.update("update objetivo_habito set created_at = '2027-01-10T15:00:00Z' where objetivo_id = ?", meta);
        valor(habito, "2027-01-12", 6);
        ok(chamar(token, HttpMethod.PUT, "/habitos/" + habito + "/metrica/dia", Map.of("valor", 6)));
        assertThat(avanco(meta)).isEqualTo(12);

        ok(chamar(token, HttpMethod.PUT, "/habitos/" + habito + "/metrica/dia", Map.of("valor", 4)));

        assertThat(avanco(meta)).isEqualTo(10);
    }

    @Test
    void deveManterSomaDeHabitoPausadoEExcluido() {
        UUID habito = habitoMetrica(token, "Correr", "km");
        valor(habito, "2027-02-01", 14);
        UUID meta = metaDoHabito(habito);

        ok(chamar(token, HttpMethod.POST, "/habitos/" + habito + "/pausar", null));
        assertThat(avanco(meta)).isEqualTo(14);
        assertThat(chamar(token, HttpMethod.DELETE, "/habitos/" + habito, null).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(alvo(meta(meta))).containsEntry("avanco", 14).containsEntry("unidade", "km")
                .containsEntry("habitoTitulo", "Correr").containsEntry("habitoExcluido", true);
        // Editar só o valor não exige que o hábito ainda exista.
        ok(chamar(token, HttpMethod.PATCH, "/objetivos/" + meta,
                Map.of("alvo", Map.of("valor", 100, "habitoId", habito.toString()))));
    }

    @Test
    void deveRecusarHabitoDeTempoDeOutroUsuarioExcluidoEInexistenteSemAlterarNada() {
        UUID meta = criar(token, Map.of("titulo", "Ler", "alvo", Map.of("valor", 12, "unidade", "livros")));
        ResponseEntity<Map> tempo = chamar(token, HttpMethod.POST, "/habitos",
                Map.of("titulo", "Academia", "duracaoMinutos", 30, "diasSemana", List.of("SEGUNDA")));
        UUID deTempo = UUID.fromString((String) tempo.getBody().get("id"));
        UUID alheio = habitoMetrica(logar(), "Alheio", "km");
        UUID excluido = habitoMetrica(token, "Apagado", "km");
        chamar(token, HttpMethod.DELETE, "/habitos/" + excluido, null);

        assertProblema(definirFonte(meta, deTempo), CONFLICT, "Hábito não é de métrica");
        for (UUID habito : List.of(alheio, excluido, UUID.randomUUID())) {
            assertProblema(definirFonte(meta, habito), NOT_FOUND, "Hábito não encontrado");
            assertThat(vinculos(habito)).isZero();
        }
        assertThat(alvo(meta(meta))).containsEntry("fonte", "MANUAL").containsEntry("unidade", "livros");
        assertThat(vinculos(deTempo)).isZero();
    }

    @Test
    void deveExigirMetaAtivaSoQuandoOVinculoENovo() {
        UUID vinculado = habitoMetrica(token, "Correr", "km");
        UUID solto = habitoMetrica(token, "Nadar", "m");
        UUID meta = criar(token, Map.of("titulo", "Treinar"));
        ok(chamar(token, HttpMethod.PATCH, "/habitos/" + vinculado, Map.of("objetivoIds", List.of(meta.toString()))));
        ok(chamar(token, HttpMethod.POST, "/objetivos/" + meta + "/concluir", null));

        assertProblema(definirFonte(meta, solto), CONFLICT, "Meta não está ativa");
        assertThat(vinculos(solto)).isZero();
        ok(definirFonte(meta, vinculado));
    }

    @Test
    void deveRecusarLancamentoManualETrocarAFonteSemSomarOsAntigos() {
        UUID habito = habitoMetrica(token, "Correr", "km");
        valor(habito, "2027-02-01", 14);
        UUID meta = criar(token, Map.of("titulo", "Correr", "inicio", "2027-01-01",
                "alvo", Map.of("valor", 500, "unidade", "km")));
        UUID lancamento = UUID.randomUUID();
        ok(lancar(meta, lancamento, HOJE, 5));

        ok(definirFonte(meta, habito));

        assertThat(avanco(meta)).isEqualTo(14);
        assertProblema(lancar(meta, UUID.randomUUID(), HOJE, 5), CONFLICT, "Alvo somado por hábito");
        assertProblema(chamar(token, HttpMethod.PATCH, caminho(meta) + "/" + lancamento, Map.of("valor", 1)),
                CONFLICT, "Alvo somado por hábito");
        assertProblema(chamar(token, HttpMethod.DELETE, caminho(meta) + "/" + lancamento, null),
                CONFLICT, "Alvo somado por hábito");
        assertThat(linhas(meta)).isEqualTo(1);
        assertThat(avanco(meta)).isEqualTo(14);
    }

    @Test
    void deveTerminarAEvolucaoNoMesmoValorDoAvanco() {
        UUID habito = habitoMetrica(token, "Correr", "km");
        valor(habito, "2027-02-01", 8);
        valor(habito, "2027-02-03", 6);
        UUID meta = metaDoHabito(habito);

        Map<?, ?> evolucao = chamar(token, HttpMethod.GET, "/objetivos/" + meta + "/evolucao", null).getBody();

        assertThat(evolucao.get("antesDoHistorico")).isEqualTo(0);
        assertThat((List<?>) evolucao.get("pontos")).isEmpty();
        assertThat((Map<?, ?>) evolucao.get("alvo")).isEqualTo(Map.of("valor", 500, "unidade", "km", "pontos",
                List.of(Map.of("data", "2027-02-01", "valorNoDia", 8, "acumulado", 8),
                        Map.of("data", "2027-02-03", "valorNoDia", 6, "acumulado", 14))));
        assertThat(avanco(meta)).isEqualTo(14);
    }

    @Test
    void deveRecusarNoBancoFonteDuplaOuAusente() {
        UUID habito = habitoMetrica(token, "Correr", "km");
        UUID meta = metaDoHabito(habito);

        assertThatThrownBy(() -> jdbc.update("update objetivo set alvo_unidade = 'km' where id = ?", meta))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update objetivo set alvo_habito_id = null where id = ?", meta))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update objetivo set alvo_valor = null where id = ?", meta))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID habitoMetrica(String dono, String titulo, String unidade) {
        ResponseEntity<Map> response = chamar(dono, HttpMethod.POST, "/habitos", Map.of(
                "titulo", titulo, "tipo", "METRICA", "unidade", unidade, "metaDiaria", 5, "diasSemana",
                List.of("SEGUNDA", "TERCA", "QUARTA", "QUINTA", "SEXTA", "SABADO", "DOMINGO")));
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString((String) response.getBody().get("id"));
    }

    private void valor(UUID habito, String data, int valor) {
        jdbc.update("""
                insert into habito_metrica_dia (id, usuario_id, habito_id, data, valor, meta_dia, created_at, updated_at)
                select gen_random_uuid(), usuario_id, id, cast(? as date), ?, 5, now(), now() from habito where id = ?
                on conflict (habito_id, data) do update set valor = excluded.valor
                """, data, valor, habito);
    }

    private UUID metaDoHabito(UUID habito) {
        return criar(token, Map.of("titulo", "Correr", "inicio", "2027-01-01",
                "alvo", Map.of("valor", 500, "habitoId", habito.toString())));
    }

    private ResponseEntity<Map> definirFonte(UUID meta, UUID habito) {
        return chamar(token, HttpMethod.PATCH, "/objetivos/" + meta,
                Map.of("alvo", Map.of("valor", 12, "habitoId", habito.toString())));
    }

    private int vinculos(UUID habito) {
        return jdbc.queryForObject("select count(*) from objetivo_habito where habito_id = ?", Integer.class, habito);
    }

    private static Map<String, Object> alvo(Map<?, ?> meta) {
        return (Map<String, Object>) meta.get("alvo");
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
