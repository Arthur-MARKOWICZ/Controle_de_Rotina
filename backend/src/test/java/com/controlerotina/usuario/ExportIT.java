package com.controlerotina.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.jwt.JwtAuthenticationFilter;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class ExportIT {

    private static final String SENHA = "Senha@123";
    /** 2026-11-24 23:50 BRT (já 25/11 em UTC). */
    private static final Instant AGORA = Instant.parse("2026-11-25T02:50:00Z");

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

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired Relogio relogio;

    private UUID usuarioId;
    private UUID usuarioBId;
    private String accessToken;
    private DadosUsuarioSeeder.Ids idsA;
    private DadosUsuarioSeeder.Ids idsB;

    @BeforeEach
    void setUp() {
        relogio.agora = AGORA;
        DadosUsuarioSeeder seeder = new DadosUsuarioSeeder(jdbc);
        String email = "export-" + UUID.randomUUID() + "@email.com";
        accessToken = cadastrarELogar(email);
        usuarioId = UUID.fromString(chamar(HttpMethod.GET, "/me", accessToken).getBody().get("id").toString());
        idsA = seeder.popularTudo(usuarioId);
        usuarioBId = seeder.criarUsuario("outro-" + UUID.randomUUID() + "@email.com");
        idsB = seeder.popularTudo(usuarioBId);
    }

    @AfterEach
    void restaurarRelogio() {
        relogio.agora = AGORA;
    }

    @Test
    void deveExportarTodosOsDominiosComoAnexo() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/me/export", accessToken);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .isEqualTo("attachment; filename=\"controle-rotina-export-2026-11-24.json\"");
        Map<String, Object> body = response.getBody();
        assertThat(body).containsEntry("versao", 1).containsEntry("geradoEm", "2026-11-25T02:50:00Z");
        assertThat((Map<String, Object>) body.get("conta")).containsEntry("id", usuarioId.toString());
        assertThat(ids(body, "tarefas")).containsExactlyInAnyOrder(
                idsA.get("tarefa").toString(), idsA.get("subtarefa").toString(), idsA.get("tarefaApagada").toString());
        assertThat(ids(body, "projetos")).hasSize(2);
        assertThat(ids(body, "reservasProjeto")).containsExactly(idsA.get("reserva").toString());
        assertThat(ids(body, "tags")).containsExactly(idsA.get("tag").toString());
        assertThat((List<?>) body.get("vinculosTag")).hasSize(4);
        assertThat(ids(body, "habitos")).hasSize(2);
        assertThat(ids(body, "itensDecidir")).containsExactly(idsA.get("itemDecidir").toString());
        assertThat(ids(body, "pendencias")).containsExactly(idsA.get("espera").toString());
        assertThat(ids(body, "objetivos")).hasSize(3);
        assertThat((List<?>) body.get("vinculosObjetivo")).hasSize(4);
        assertThat(ids(body, "capacidadeOverrides")).containsExactly(idsA.get("capacidadeOverride").toString());
        assertThat(ids(body, "janelasHorario")).containsExactly(idsA.get("janelaHorario").toString());
        assertThat(item(body, "janelasHorario", idsA.get("janelaHorario")))
                .containsEntry("diaSemana", "SEGUNDA")
                .containsEntry("inicio", "19:00")
                .containsEntry("fim", "22:00");
        assertThat(ids(body, "planos")).containsExactly(idsA.get("plano").toString());
        assertThat(ids(body, "blocosPlano")).containsExactlyInAnyOrder(
                idsA.get("blocoTarefa").toString(), idsA.get("blocoHabito").toString());
        assertThat(ids(body, "execucoes")).containsExactly(idsA.get("execucao").toString());
        assertThat(ids(body, "pausasExecucao")).containsExactly(idsA.get("execucaoPausa").toString());
        assertThat(ids(body, "eventosXp")).containsExactly(idsA.get("xpEvento").toString());
        assertThat((List<?>) body.get("githubSugestoes")).isEmpty();
        assertThat(ids(body, "marcos")).containsExactlyInAnyOrder(
                idsA.get("marcoSemanas").toString(), idsA.get("marcoHoras").toString());
    }

    @Test
    void deveExportarOsTresMarcosDoTitularENenhumDeOutroUsuario() {
        UUID terceiro = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO marco (id, usuario_id, tipo, objetivo_id, limite, alcancado_em, created_at)
                VALUES (?, ?, 'SEMANAS_CUMPRIDAS', NULL, 4, ?, now())
                """, terceiro, usuarioId, LocalDate.of(2026, 11, 22));

        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(ids(body, "marcos"))
                .containsExactlyInAnyOrder(idsA.get("marcoSemanas").toString(), idsA.get("marcoHoras").toString(),
                        terceiro.toString())
                .doesNotContain(idsB.get("marcoSemanas").toString(), idsB.get("marcoHoras").toString());
        assertThat(item(body, "marcos", terceiro))
                .containsEntry("tipo", "SEMANAS_CUMPRIDAS")
                .containsEntry("limite", 4)
                .containsEntry("objetivoId", null)
                .containsEntry("alcancadoEm", "2026-11-22");
        assertThat(item(body, "marcos", idsA.get("marcoHoras")))
                .containsEntry("tipo", "HORAS_OBJETIVO")
                .containsEntry("limite", 10)
                .containsEntry("objetivoId", idsA.get("objetivo").toString())
                .containsEntry("alcancadoEm", "2026-11-20");
    }

    @Test
    void deveExportarSugestoesGithubComProjetoNomeAtual() {
        UUID pendente = inserirSugestao(usuarioId, idsA.get("projeto"), "dono/app", 1, 1001L, "PENDENTE");
        UUID descartada = inserirSugestao(usuarioId, idsA.get("projeto"), "dono/app", 2, 1002L, "DESCARTADA");
        UUID aceita = inserirSugestao(usuarioId, idsA.get("projeto"), "dono/app", 3, 1003L, "ACEITA");
        UUID deOutro = inserirSugestao(usuarioBId, idsB.get("projeto"), "outro/app", 1, 2001L, "PENDENTE");

        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(ids(body, "githubSugestoes"))
                .containsExactlyInAnyOrder(pendente.toString(), descartada.toString(), aceita.toString())
                .doesNotContain(deOutro.toString());
        assertThat(item(body, "githubSugestoes", pendente))
                .containsEntry("status", "PENDENTE")
                .containsEntry("githubIssueId", 1001)
                .containsEntry("githubRepo", "dono/app")
                .containsEntry("projetoNome", "Projeto");
        assertThat(item(body, "githubSugestoes", descartada))
                .containsEntry("status", "DESCARTADA")
                .containsEntry("projetoNome", "Projeto");
        assertThat(item(body, "githubSugestoes", aceita))
                .containsEntry("status", "ACEITA")
                .containsEntry("projetoNome", "Projeto");
    }

    @Test
    void variasSugestoesNoExportDevemCompartilharProjetoNomeEmBatch() {
        UUID a = inserirSugestao(usuarioId, idsA.get("projeto"), "dono/app", 4, 1004L, "PENDENTE");
        UUID b = inserirSugestao(usuarioId, idsA.get("projeto"), "dono/app", 5, 1005L, "PENDENTE");

        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(item(body, "githubSugestoes", a)).containsEntry("projetoNome", "Projeto");
        assertThat(item(body, "githubSugestoes", b)).containsEntry("projetoNome", "Projeto");
    }

    @Test
    void projetoInacessivelNoExportDeveUsarRotuloProjetoRemovido() {
        UUID sugestaoId = inserirSugestao(usuarioId, idsB.get("projeto"), "outro/app", 8, 1008L, "PENDENTE");

        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(item(body, "githubSugestoes", sugestaoId))
                .containsEntry("projetoId", idsB.get("projeto").toString())
                .containsEntry("projetoNome", "(projeto removido)");
    }

    @Test
    void exclusaoDeContaDeveRemoverSugestoesGithubPorCascata() {
        UUID sugestaoId = inserirSugestao(usuarioId, idsA.get("projeto"), "dono/app", 9, 9009L, "PENDENTE");
        HttpHeaders headers = bearer(accessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        assertThat(restTemplate.exchange("/me", HttpMethod.DELETE,
                new HttpEntity<>(Map.of("senhaAtual", SENHA), headers), Void.class).getStatusCode())
                .isEqualTo(NO_CONTENT);

        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_sugestao WHERE id = ?", Long.class, sugestaoId)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM github_sugestao WHERE usuario_id = ?", Long.class, usuarioId)).isZero();
    }

    private UUID inserirSugestao(
            UUID dono, UUID projetoId, String repo, int numero, long issueId, String status
    ) {
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(AGORA);
        jdbc.update("""
                INSERT INTO github_sugestao
                  (id, usuario_id, projeto_id, github_repo, github_issue_numero, github_issue_id,
                   titulo, corpo, url, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'Titulo', 'Corpo', ?, ?, ?, ?)
                """,
                id,
                dono,
                projetoId,
                repo,
                numero,
                issueId,
                "https://github.com/" + repo + "/issues/" + numero,
                status,
                ts,
                ts);
        return id;
    }

    @Test
    void naoDeveConterNenhumIdDeOutroUsuario() {
        ResponseEntity<String> response = restTemplate.exchange(
                "/me/export", HttpMethod.GET, new HttpEntity<>(bearer(accessToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        idsB.porNome().values().forEach(id -> assertThat(response.getBody()).doesNotContain(id.toString()));
    }

    @Test
    void deveExportarLembretesDoHabito() {
        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(item(body, "habitos", idsA.get("habito"))).containsEntry("lembretesMinutosAntes", List.of(0, 10));
        assertThat(item(body, "habitos", idsA.get("habitoApagado"))).containsEntry("lembretesMinutosAntes", List.of());
    }

    @Test
    void deveIncluirRegistrosApagadosEArquivadosComSeuEstado() {
        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(item(body, "tarefas", idsA.get("tarefaApagada")).get("deletedAt")).isNotNull();
        assertThat(item(body, "habitos", idsA.get("habitoApagado")).get("deletedAt")).isNotNull();
        assertThat(item(body, "projetos", idsA.get("projetoArquivado"))).containsEntry("status", "ARQUIVADO");
        assertThat(item(body, "objetivos", idsA.get("objetivoArquivado")))
                .containsEntry("status", "ARQUIVADO")
                .extractingByKey("arquivadoEm").isNotNull();
    }

    @Test
    void deveExportarAlvoELancamentosInclusiveDeMetaArquivadaSoDoDono() {
        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(item(body, "objetivos", idsA.get("objetivoArquivado")).get("alvo"))
                .asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.MAP)
                .containsEntry("valor", 12).containsEntry("unidade", "livros").containsEntry("habitoId", null);
        assertThat(ids(body, "lancamentosObjetivo")).containsExactlyInAnyOrder(
                idsA.get("lancamento").toString(), idsA.get("lancamentoArquivado").toString());
        assertThat(item(body, "lancamentosObjetivo", idsA.get("lancamentoArquivado")))
                .containsEntry("objetivoId", idsA.get("objetivoArquivado").toString())
                .containsEntry("data", "2026-11-19")
                .containsEntry("valor", 2);
    }

    @Test
    void deveExportarOHabitoFonteDoAlvo() {
        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        Map<String, Object> esperado = new java.util.HashMap<>();
        esperado.put("valor", 500);
        esperado.put("unidade", null);
        esperado.put("habitoId", idsA.get("habito").toString());
        assertThat(item(body, "objetivos", idsA.get("objetivoDoHabito")).get("alvo")).isEqualTo(esperado);
    }

    @Test
    void deveExportarInicioDaMeta() {
        jdbc.update("UPDATE objetivo SET inicio = '2026-01-02' WHERE id = ?", idsA.get("objetivo"));

        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(item(body, "objetivos", idsA.get("objetivo"))).containsEntry("inicio", "2026-01-02");
        assertThat(item(body, "objetivos", idsA.get("objetivoArquivado"))).containsEntry("inicio", null);
    }

    @Test
    void deveExportarVinculoComIssueGithubInclusiveDeTarefaApagada() {
        vincular(idsA.get("tarefa"), 12);
        vincular(idsA.get("tarefaApagada"), 13);
        vincular(idsB.get("tarefa"), 12);

        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(item(body, "tarefas", idsA.get("tarefa")))
                .containsEntry("githubRepo", "dono/repo")
                .containsEntry("githubIssueNumero", 12)
                .containsEntry("githubIssueUrl", "https://github.com/dono/repo/issues/12")
                .containsEntry("githubIssueId", 9_012);
        assertThat(item(body, "tarefas", idsA.get("tarefaApagada")))
                .containsEntry("githubIssueNumero", 13)
                .containsEntry("githubIssueId", 9_013)
                .extractingByKey("deletedAt").isNotNull();
        assertThat(item(body, "tarefas", idsA.get("subtarefa")))
                .containsEntry("githubRepo", null)
                .containsEntry("githubIssueNumero", null)
                .containsEntry("githubIssueUrl", null)
                .containsEntry("githubIssueId", null);
        assertThat(ids(body, "tarefas")).doesNotContain(idsB.get("tarefa").toString());
    }

    private void vincular(UUID tarefaId, int numero) {
        jdbc.update("""
                update tarefa
                   set github_repo = 'dono/repo',
                       github_issue_numero = ?,
                       github_issue_url = ?,
                       github_issue_id = ?
                 where id = ?
                """, numero, "https://github.com/dono/repo/issues/" + numero, 9_000L + numero, tarefaId);
    }

    @Test
    void deveExportarRepoDoProjetoInclusiveArquivadoSemToken() {
        ligarRepo(idsA.get("projeto"), 10L, "dono/app");
        ligarRepo(idsA.get("projetoArquivado"), 11L, "dono/velho");
        ligarRepo(idsB.get("projeto"), 10L, "dono/app");

        ResponseEntity<String> bruto = restTemplate.exchange(
                "/me/export", HttpMethod.GET, new HttpEntity<>(bearer(accessToken)), String.class);
        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(item(body, "projetos", idsA.get("projeto")))
                .containsEntry("githubRepoId", 10).containsEntry("githubRepo", "dono/app");
        assertThat(item(body, "projetos", idsA.get("projetoArquivado")))
                .containsEntry("status", "ARQUIVADO").containsEntry("githubRepoId", 11);
        assertThat(ids(body, "projetos")).doesNotContain(idsB.get("projeto").toString());
        assertThat(bruto.getBody()).doesNotContain("ghs_").doesNotContainIgnoringCase("\"token\"");
    }

    @Test
    void projetoSemRepoDeveExportarCamposNulos() {
        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat(item(body, "projetos", idsA.get("projeto")))
                .containsEntry("githubRepoId", null).containsEntry("githubRepo", null);
    }

    private void ligarRepo(UUID projetoId, long repoId, String repo) {
        jdbc.update("update projeto set github_repo_id = ?, github_repo = ? where id = ?", repoId, repo, projetoId);
    }

    @Test
    void contaSemDadosDeveTrazerListasVaziasECapacidadePadrao() {
        String token = cadastrarELogar("vazio-" + UUID.randomUUID() + "@email.com");
        UUID id = UUID.fromString(chamar(HttpMethod.GET, "/me", token).getBody().get("id").toString());
        long capacidadePadrao = jdbc.queryForObject(
                "SELECT count(*) FROM capacidade_semanal WHERE usuario_id = ?", Long.class, id);

        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", token).getBody();

        assertThat((List<?>) body.get("tarefas")).isEmpty();
        assertThat((List<?>) body.get("planos")).isEmpty();
        assertThat((List<?>) body.get("vinculosTag")).isEmpty();
        assertThat((List<?>) body.get("blocosPlano")).isEmpty();
        assertThat((List<?>) body.get("janelasHorario")).isEmpty();
        assertThat((List<?>) body.get("marcos")).isEmpty();
        assertThat(capacidadePadrao).isPositive();
        assertThat((List<?>) body.get("capacidadeSemanal")).hasSize((int) capacidadePadrao);
    }

    @Test
    void naoDeveConterSenhaNemRefreshToken() {
        String hashRefresh = jdbc.queryForObject(
                "SELECT token_hash FROM refresh_token WHERE id = ?", String.class, idsA.get("refreshToken"));

        ResponseEntity<String> response = restTemplate.exchange(
                "/me/export", HttpMethod.GET, new HttpEntity<>(bearer(accessToken)), String.class);

        assertThat(response.getBody())
                .doesNotContainIgnoringCase("senha")
                .doesNotContainIgnoringCase("refresh")
                .doesNotContain(hashRefresh);
    }

    @Test
    void nomeDoArquivoDeveVirarODiaNaMeiaNoiteBrt() {
        relogio.agora = Instant.parse("2026-11-25T03:00:00Z");

        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/me/export", accessToken);

        assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("controle-rotina-export-2026-11-25.json");
    }

    @Test
    void semTokenDeveRetornar401NaoAutorizado() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/me/export", null);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(response.getBody()).containsEntry("title", "Não autorizado");
    }

    @Test
    void tokenComAssinaturaInvalidaDeveRetornar401NaoAutorizado() {
        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/me/export", accessToken + "x");

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(response.getBody()).containsEntry("title", "Não autorizado");
    }

    @Test
    void contaExcluidaDeveRetornar401ContaExcluida() {
        String email = "excluida-" + UUID.randomUUID() + "@email.com";
        String dispositivo1 = cadastrarELogar(email);
        String dispositivo2 = login(email);
        HttpHeaders headers = bearer(dispositivo1);
        headers.setContentType(MediaType.APPLICATION_JSON);
        assertThat(restTemplate.exchange("/me", HttpMethod.DELETE,
                new HttpEntity<>(Map.of("senhaAtual", SENHA), headers), Void.class).getStatusCode())
                .isEqualTo(NO_CONTENT);

        ResponseEntity<Map> response = chamar(HttpMethod.GET, "/me/export", dispositivo2);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(response.getBody()).containsEntry("title", JwtAuthenticationFilter.TITULO_CONTA_EXCLUIDA);
    }

    @Test
    void deveExportarAOpcaoDeResumoPorEmailSoDaPropriaConta() {
        jdbc.update("update usuario set resumo_email = true where id = ?", usuarioBId);
        Map<String, Object> desligada = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();
        jdbc.update("update usuario set resumo_email = true where id = ?", usuarioId);
        Map<String, Object> ligada = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat((Map<String, Object>) desligada.get("conta")).containsEntry("resumoEmail", false);
        assertThat((Map<String, Object>) ligada.get("conta")).containsEntry("resumoEmail", true);
    }

    @Test
    void deveExportarOMotivoDeCadaBlocoSoDaPropriaConta() {
        String sql = "update bloco_plano set motivo = ?::jsonb where id = ?";
        jdbc.update(sql, "{\"origem\":\"PRIORIDADE\",\"prioridade\":\"ALTA\",\"prazo\":\"2026-11-26\","
                + "\"atrasada\":false,\"saldoMinutos\":60}", idsA.get("blocoTarefa"));
        jdbc.update(sql, "{\"origem\":\"PRIORIDADE\",\"saldoMinutos\":7777}", idsB.get("blocoTarefa"));

        ResponseEntity<String> bruto = restTemplate.exchange(
                "/me/export", HttpMethod.GET, new HttpEntity<>(bearer(accessToken)), String.class);
        Map<String, Object> body = chamar(HttpMethod.GET, "/me/export", accessToken).getBody();

        assertThat((Map<String, Object>) item(body, "blocosPlano", idsA.get("blocoTarefa")).get("motivo"))
                .containsEntry("origem", "PRIORIDADE")
                .containsEntry("prioridade", "ALTA")
                .containsEntry("prazo", "2026-11-26")
                .containsEntry("saldoMinutos", 60);
        assertThat(item(body, "blocosPlano", idsA.get("blocoHabito"))).containsEntry("motivo", null);
        assertThat(bruto.getBody()).doesNotContain("7777");
    }

    private static List<String> ids(Map<String, Object> body, String secao) {
        return ((List<Map<String, Object>>) body.get(secao)).stream().map(m -> m.get("id").toString()).toList();
    }

    private static Map<String, Object> item(Map<String, Object> body, String secao, UUID id) {
        return ((List<Map<String, Object>>) body.get(secao)).stream()
                .filter(m -> id.toString().equals(m.get("id")))
                .findFirst()
                .orElseThrow();
    }

    private String cadastrarELogar(String email) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        assertThat(restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        return login(email);
    }

    private String login(String email) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        return login.getBody().get("accessToken").toString();
    }

    private ResponseEntity<Map> chamar(HttpMethod method, String path, String token) {
        return restTemplate.exchange(path, method, new HttpEntity<>(bearer(token)), Map.class);
    }

    private static HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }
}
