package com.controlerotina.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.capacidade.entity.CapacidadeOverride;
import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.capacidade.repository.CapacidadeOverrideRepository;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.planner.service.PlannerGeracaoService;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class PlanoMotivoIT {

    private static final String SENHA = "Senha@123";
    private static final LocalDate TERCA = LocalDate.of(2026, 10, 20);
    private static final Instant AGORA = Instant.parse("2026-10-20T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @TestConfiguration
    static class RelogioConfig {
        @Bean
        @Primary
        Clock relogioFixo() {
            return Clock.fixed(AGORA, ZoneOffset.UTC);
        }
    }

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired CapacidadeOverrideRepository overrideRepository;
    @Autowired TarefaRepository tarefaRepository;
    @Autowired HabitoRepository habitoRepository;
    @Autowired PlannerGeracaoService plannerGeracaoService;

    private String token;
    private UUID usuarioId;

    @BeforeEach
    void cadastrar() {
        token = cadastrarELogar();
        usuarioId = UUID.fromString(chamar(HttpMethod.GET, "/me", token, null).getBody().get("id").toString());
    }

    @Test
    void geracaoDeveDevolverReservaPrioridadeEHabito() {
        capacidade(3);
        UUID projeto = UUID.fromString(criado("/projetos", Map.of("nome", "TCC")).get("id").toString());
        criado("/projetos/" + projeto + "/reservas", Map.of("diaSemana", "TERCA", "minutosReservados", 60));
        UUID doProjeto = tarefa("Do projeto", Prioridade.BAIXA, 60);
        jdbc.update("update tarefa set projeto_id = ? where id = ?", projeto, doProjeto);
        UUID livre = tarefa("Livre", Prioridade.ALTA, 60);
        UUID habito = habito("Meditar", 30);

        Map<String, Object> plano = gerar();

        assertThat(motivo(blocoDe(plano, "tarefaId", doProjeto))).containsEntry("origem", "RESERVA_PROJETO");
        assertThat(motivo(blocoDe(plano, "tarefaId", livre)))
                .containsEntry("origem", "PRIORIDADE")
                .containsEntry("prioridade", "ALTA")
                .containsEntry("prazo", "2026-10-25")
                .containsEntry("atrasada", false)
                .containsEntry("saldoMinutos", 60);
        assertThat(motivo(blocoDe(plano, "habitoId", habito))).containsEntry("origem", "HABITO")
                .containsEntry("prioridade", null).containsEntry("saldoMinutos", null);
    }

    @Test
    void editarATarefaNaoDeveMudarOMotivoGravado() {
        capacidade(2);
        UUID id = tarefa("A", Prioridade.ALTA, 60);
        Map<String, Object> plano = gerar();

        jdbc.update("update tarefa set prioridade = 'BAIXA', prazo = prazo + interval '5 days' where id = ?", id);

        assertThat(motivo(blocoDe(buscar(plano), "tarefaId", id)))
                .containsEntry("prioridade", "ALTA")
                .containsEntry("prazo", "2026-10-25");
    }

    @Test
    void inclusaoManualDeTarefaEHabitoDeveTerOrigemManual() {
        capacidade(4);
        Map<String, Object> plano = gerar();
        UUID tarefa = tarefa("Extra", Prioridade.MEDIA, 60);
        UUID habito = habito("Meditar", 30);

        adicionar(plano, Map.of("tarefaId", tarefa.toString()));
        Map<String, Object> depois = adicionar(plano, Map.of("habitoId", habito.toString()));

        assertThat(motivo(blocoDe(depois, "tarefaId", tarefa))).containsEntry("origem", "MANUAL");
        assertThat(motivo(blocoDe(depois, "habitoId", habito))).containsEntry("origem", "MANUAL");
    }

    @Test
    void execucaoForaDoPlanoDeTarefaEHabitoDeveTerOrigemAvulso() {
        UUID tarefa = tarefa("Solta", Prioridade.MEDIA, 60);
        UUID habito = habito("Correr", 30);

        assertThat(chamar(HttpMethod.POST, "/tarefas/" + tarefa + "/iniciar", token, Map.of("duracaoMinutos", 30))
                .getStatusCode()).isEqualTo(CREATED);
        assertThat(chamar(HttpMethod.POST, "/habitos/" + habito + "/iniciar", token, null)
                .getStatusCode().is2xxSuccessful()).isTrue();

        assertThat(origemGravada("tarefa_id", tarefa)).isEqualTo("AVULSO");
        assertThat(origemGravada("habito_id", habito)).isEqualTo("AVULSO");
    }

    @Test
    void divisaoDeveCopiarOMotivoParaAsPartes() {
        capacidade(2);
        assertThat(restTemplate.exchange("/capacidades/janelas", HttpMethod.PUT,
                new HttpEntity<>(List.of(
                        Map.of("diaSemana", "TERCA", "inicio", "07:00", "fim", "08:00"),
                        Map.of("diaSemana", "TERCA", "inicio", "19:00", "fim", "20:00")), headers(token)),
                String.class).getStatusCode()).isEqualTo(OK);
        tarefa("A", Prioridade.ALTA, 90);
        Map<String, Object> plano = gerar();
        Map<String, Object> original = blocos(plano).getFirst();

        ResponseEntity<Map> dividido = chamar(HttpMethod.POST,
                "/planos/" + plano.get("id") + "/blocos/" + original.get("id") + "/dividir", token, null);

        assertThat(dividido.getStatusCode()).isEqualTo(OK);
        assertThat(blocos((Map<String, Object>) dividido.getBody())).hasSize(2)
                .allSatisfy(b -> assertThat(motivo(b)).isEqualTo(motivo(original)));
    }

    @Test
    void aceitarPropostaDeveCopiarOMotivoDoBlocoConcluido() {
        capacidade(4);
        UUID id = tarefa("A", Prioridade.ALTA, 60);
        Map<String, Object> plano = gerar();
        aprovar(plano);
        Map<String, Object> original = blocoDe(plano, "tarefaId", id);
        ResponseEntity<Map> inicio = chamar(HttpMethod.POST, "/execucoes/iniciar", token,
                Map.of("blocoId", original.get("id")));
        assertThat(chamar(HttpMethod.POST, "/execucoes/" + inicio.getBody().get("id") + "/concluir", token, null)
                .getStatusCode()).isEqualTo(OK);
        jdbc.update("update tarefa set prioridade = 'BAIXA' where id = ?", id);
        UUID propostaId = plannerGeracaoService.gerarProposta(usuarioId, TERCA).getPropostaId();

        ResponseEntity<Map> aceito = chamar(HttpMethod.POST,
                "/planos/propostas/" + propostaId + "/aceitar", token, null);

        assertThat(aceito.getStatusCode()).isEqualTo(OK);
        Map<String, Object> copia = blocoDe(aceito.getBody(), "tarefaId", id);
        assertThat(copia.get("id")).isNotEqualTo(original.get("id"));
        assertThat(motivo(copia)).isEqualTo(motivo(original));
    }

    @Test
    void blocoAnteriorAMudancaDeveVirComMotivoNuloEORestanteIgual() {
        capacidade(2);
        UUID id = tarefa("A", Prioridade.ALTA, 60);
        Map<String, Object> plano = gerar();
        jdbc.update("update bloco_plano set motivo = null where plano_id = ?::uuid", plano.get("id"));

        Map<String, Object> bloco = blocoDe(buscar(plano), "tarefaId", id);

        assertThat(bloco).containsEntry("motivo", null).containsEntry("duracaoMinutos", 60)
                .containsEntry("ordem", 1);
    }

    @Test
    void itemForaDoPrazoDeveInformarMinutosForaEPrazo() {
        capacidade(1);
        tarefaRepository.save(new Tarefa(UUID.randomUUID(), usuarioId, "Longa", "d", Prioridade.ALTA,
                Instant.parse("2026-10-20T21:00:00Z"), StatusTarefa.PENDENTE, 105, AGORA, AGORA));

        Map<String, Object> plano = gerar();

        assertThat(itens(buscar(plano))).singleElement().satisfies(item -> assertThat(item)
                .containsEntry("minutosFora", 45).containsEntry("prazo", "2026-10-20"));
    }

    @Test
    void itemDeAjusteManualDeveVirSemMinutosForaNemPrazo() {
        capacidade(1);
        tarefa("Cabe", Prioridade.ALTA, 60);
        Map<String, Object> plano = gerar();
        UUID estoura = tarefa("Estoura", Prioridade.MEDIA, 60);
        tarefa("Fica fora", Prioridade.BAIXA, 60);

        Map<String, Object> depois = adicionar(plano, Map.of("tarefaId", estoura.toString()));

        assertThat(itens(depois)).isNotEmpty().allSatisfy(item -> assertThat(item)
                .containsEntry("minutosFora", null).containsEntry("prazo", null));
    }

    @Test
    void itemGravadoAntesDaMudancaDeveDesserializarComNulos() {
        capacidade(1);
        Map<String, Object> plano = gerar();
        jdbc.update("update plano set itens_nao_alocados = ?::jsonb, tem_conflito = true where id = ?::uuid",
                "[{\"tipo\":\"TAREFA\",\"id\":\"" + UUID.randomUUID()
                        + "\",\"titulo\":\"Antiga\",\"duracaoMinutos\":60,\"motivo\":\"CAPACIDADE\"}]",
                plano.get("id"));

        assertThat(itens(buscar(plano))).singleElement().satisfies(item -> assertThat(item)
                .containsEntry("titulo", "Antiga").containsEntry("minutosFora", null).containsEntry("prazo", null));
    }

    @Test
    void outroUsuarioDeveReceber404SemMotivo() {
        capacidade(2);
        tarefa("A", Prioridade.ALTA, 60);
        Map<String, Object> plano = gerar();

        ResponseEntity<String> resposta = restTemplate.exchange("/planos/" + plano.get("id"), HttpMethod.GET,
                new HttpEntity<>(headers(cadastrarELogar())), String.class);

        assertThat(resposta.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(String.valueOf(resposta.getBody())).doesNotContain("motivo");
    }

    @Test
    void outroUsuarioNaoDeveAdicionarBlocoNemCriarMotivo() {
        capacidade(2);
        Map<String, Object> plano = gerar();
        UUID id = tarefa("A", Prioridade.ALTA, 60);

        ResponseEntity<Map> resposta = chamar(HttpMethod.POST, "/planos/" + plano.get("id") + "/blocos",
                cadastrarELogar(), Map.of("tarefaId", id.toString()));

        assertThat(resposta.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(resposta.getBody()).containsEntry("title", "Plano não encontrado");
        assertThat(blocos(buscar(plano))).isEmpty();
    }

    @Test
    void semTokenDeveRetornar401() {
        assertThat(restTemplate.getForEntity("/planos/" + UUID.randomUUID(), String.class).getStatusCode())
                .isEqualTo(UNAUTHORIZED);
    }

    // ---------------------------------------------------------------- helpers

    private String cadastrarELogar() {
        String email = "motivo-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                Map.of("nome", "Ana", "email", email, "senha", SENHA), Map.class).getStatusCode())
                .isEqualTo(CREATED);
        return restTemplate.postForEntity("/auth/login", Map.of("email", email, "senha", SENHA), Map.class)
                .getBody().get("accessToken").toString();
    }

    private static HttpHeaders headers(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private ResponseEntity<Map> chamar(HttpMethod metodo, String url, String token, Object corpo) {
        return restTemplate.exchange(url, metodo, new HttpEntity<>(corpo, headers(token)), Map.class);
    }

    private Map<String, Object> criado(String url, Object corpo) {
        ResponseEntity<Map> r = chamar(HttpMethod.POST, url, token, corpo);
        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        return r.getBody();
    }

    private void capacidade(int horas) {
        overrideRepository.save(new CapacidadeOverride(
                UUID.randomUUID(), usuarioId, TERCA, horas, true, AGORA, AGORA));
    }

    private UUID tarefa(String titulo, Prioridade prioridade, int minutos) {
        return tarefaRepository.save(new Tarefa(UUID.randomUUID(), usuarioId, titulo, "d", prioridade,
                Instant.parse("2026-10-25T15:00:00Z"), StatusTarefa.PENDENTE, minutos, AGORA, AGORA)).getId();
    }

    private UUID habito(String titulo, int minutos) {
        UUID id = UUID.randomUUID();
        habitoRepository.save(new Habito(id, usuarioId, titulo, null, minutos, Set.of(DiaSemana.TERCA), null,
                StatusHabito.ATIVO, 0, 0, AGORA, AGORA));
        return id;
    }

    private Map<String, Object> gerar() {
        return criado("/planos/gerar?data=" + TERCA, null);
    }

    private Map<String, Object> buscar(Map<String, Object> plano) {
        ResponseEntity<Map> r = chamar(HttpMethod.GET, "/planos/" + plano.get("id"), token, null);
        assertThat(r.getStatusCode()).isEqualTo(OK);
        return r.getBody();
    }

    private Map<String, Object> adicionar(Map<String, Object> plano, Map<String, ?> corpo) {
        return criado("/planos/" + plano.get("id") + "/blocos", corpo);
    }

    private void aprovar(Map<String, Object> plano) {
        assertThat(chamar(HttpMethod.POST, "/planos/" + plano.get("id") + "/aprovar", token, null)
                .getStatusCode()).isEqualTo(OK);
    }

    private String origemGravada(String coluna, UUID id) {
        return jdbc.queryForObject(
                "select motivo->>'origem' from bloco_plano where " + coluna + " = ?", String.class, id);
    }

    private static List<Map<String, Object>> blocos(Map<String, Object> plano) {
        return (List<Map<String, Object>>) plano.get("blocos");
    }

    private static List<Map<String, Object>> itens(Map<String, Object> plano) {
        return (List<Map<String, Object>>) plano.get("itensNaoAlocados");
    }

    private static Map<String, Object> blocoDe(Map<String, Object> plano, String chave, UUID id) {
        return blocos(plano).stream().filter(b -> id.toString().equals(b.get(chave))).findFirst().orElseThrow();
    }

    private static Map<String, Object> motivo(Map<String, Object> bloco) {
        return (Map<String, Object>) bloco.get("motivo");
    }
}
