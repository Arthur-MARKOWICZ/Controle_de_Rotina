package com.controlerotina.objetivo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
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
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.historico.PeriodoBRT;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class ObjetivoIT {

    private static final String SENHA = "Senha@123";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private String accessToken;
    private UUID usuarioId;
    private LocalDate hoje;

    @BeforeEach
    void cadastrarELogar() {
        String email = "objetivo-" + UUID.randomUUID() + "@email.com";
        accessToken = cadastrarELogar(email);
        usuarioId = jdbcTemplate.queryForObject("select id from usuario where email = ?", UUID.class, email);
        hoje = LocalDate.now(PeriodoBRT.ZONE);
    }

    @Test
    void deveRetornar401AoCriarSemToken() {
        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/objetivos", json(Map.of("titulo", "Perder 5 kg")), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void deveCriarObjetivoSoComTituloCom201() {
        ResponseEntity<Map> response = post("/objetivos", Map.of("titulo", "  Perder 5 kg  "));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        Map<String, Object> body = response.getBody();
        assertThat(body.get("titulo")).isEqualTo("Perder 5 kg");
        assertThat(body.get("status")).isEqualTo("ATIVO");
        assertThat(body.get("descricao")).isNull();
        assertThat(body.get("prazo")).isNull();
        assertThat(body.get("concluidoEm")).isNull();
        assertThat(body.get("arquivadoEm")).isNull();
        assertProgresso(body, null, null, null);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "select usuario_id, titulo, status from objetivo where id = ?", id(response));
        assertThat(row.get("usuario_id")).isEqualTo(usuarioId);
        assertThat(row.get("titulo")).isEqualTo("Perder 5 kg");
        assertThat(row.get("status")).isEqualTo("ATIVO");
    }

    @Test
    void deveAceitarPrazoDeHoje() {
        ResponseEntity<Map> response = post("/objetivos", Map.of("titulo", "Hoje", "prazo", hoje.toString()));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody().get("prazo")).isEqualTo(hoje.toString());
    }

    @Test
    void deveRetornar400QuandoTituloEmBrancoSemPersistir() {
        ResponseEntity<Map> response = post("/objetivos", Map.of("titulo", "   "));

        assertProblema(response, BAD_REQUEST, "Dados inválidos");
        assertThat(propriedadesComErro(response)).contains("titulo");
        assertThat(totalObjetivos()).isZero();
    }

    @Test
    void deveRetornar400QuandoTituloOuDescricaoExcedemLimite() {
        ResponseEntity<Map> titulo = post("/objetivos", Map.of("titulo", "a".repeat(81)));
        ResponseEntity<Map> descricao = post("/objetivos", Map.of("titulo", "Ok", "descricao", "b".repeat(501)));

        assertProblema(titulo, BAD_REQUEST, "Dados inválidos");
        assertThat(propriedadesComErro(titulo)).contains("titulo");
        assertProblema(descricao, BAD_REQUEST, "Dados inválidos");
        assertThat(propriedadesComErro(descricao)).contains("descricao");
        assertThat(totalObjetivos()).isZero();
    }

    @Test
    void deveRetornar400QuandoPrazoDeOntemSemPersistir() {
        ResponseEntity<Map> response = post("/objetivos",
                Map.of("titulo", "Ontem", "prazo", hoje.minusDays(1).toString()));

        assertProblema(response, BAD_REQUEST, "Prazo inválido");
        assertThat(totalObjetivos()).isZero();
    }

    @Test
    void deveRetornar400QuandoPrazoEmFormatoInvalidoSemPersistir() {
        ResponseEntity<Map> response = post("/objetivos", Map.of("titulo", "Formato", "prazo", "31/12/2026"));

        assertProblema(response, BAD_REQUEST, "Requisição inválida");
        assertThat(totalObjetivos()).isZero();
    }

    @Test
    void deveRetornar404ParaTodasAsOperacoesEmObjetivoDeOutroUsuario() {
        String tokenOutro = cadastrarELogar("outro-" + UUID.randomUUID() + "@email.com");
        UUID idOutro = id(restTemplate.exchange("/objetivos", HttpMethod.POST,
                autenticadoJson(tokenOutro, Map.of("titulo", "Do outro")), Map.class));

        assertProblema(get("/objetivos/" + idOutro), NOT_FOUND, "Meta não encontrada");
        assertProblema(patch(idOutro, Map.of("titulo", "Invadido")), NOT_FOUND, "Meta não encontrada");
        assertProblema(post("/objetivos/" + idOutro + "/concluir", null), NOT_FOUND, "Meta não encontrada");
        assertProblema(post("/objetivos/" + idOutro + "/arquivar", null), NOT_FOUND, "Meta não encontrada");
        assertProblema(post("/objetivos/" + idOutro + "/reabrir", null), NOT_FOUND, "Meta não encontrada");

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "select titulo, status from objetivo where id = ?", idOutro);
        assertThat(row.get("titulo")).isEqualTo("Do outro");
        assertThat(row.get("status")).isEqualTo("ATIVO");
        assertThat(get("/objetivos/" + idOutro).getBody()).doesNotContainKey("progresso");
    }

    @Test
    void deveRetornar404SemVazarProgressoDeObjetivoDeOutroUsuario() {
        String tokenOutro = cadastrarELogar("outro-progresso-" + UUID.randomUUID() + "@email.com");
        UUID idOutro = id(restTemplate.exchange("/objetivos", HttpMethod.POST,
                autenticadoJson(tokenOutro, Map.of("titulo", "Do outro")), Map.class));
        UUID tarefaOutro = id(restTemplate.exchange(
                "/tarefas",
                HttpMethod.POST,
                autenticadoJson(tokenOutro, Map.of(
                        "titulo", "Feita",
                        "duracaoMinutos", 60,
                        "objetivoIds", List.of(idOutro.toString()))),
                Map.class));
        restTemplate.exchange(
                "/tarefas/" + tarefaOutro,
                HttpMethod.PATCH,
                autenticadoJson(tokenOutro, Map.of("status", "FINALIZADA")),
                Map.class);

        ResponseEntity<Map> response = get("/objetivos/" + idOutro);

        assertProblema(response, NOT_FOUND, "Meta não encontrada");
        assertThat(response.getBody().get("detail")).isEqualTo("Meta inexistente ou sem permissão de acesso.");
        assertThat(response.getBody()).doesNotContainKey("progresso");
        assertThat(response.getBody()).doesNotContainKey("percentual");
        assertThat(response.getBody()).doesNotContainKey("minutosConcluidos");
        assertThat(response.getBody()).doesNotContainKey("minutosTotais");
    }

    @Test
    void deveBuscarDetalheComProgresso80() {
        UUID id = criar("Misto", null);
        UUID finalizada = criarTarefa("Feita", 120, List.of(id));
        criarTarefa("Pendente", 30, List.of(id));
        finalizar(finalizada);

        ResponseEntity<Map> response = get("/objetivos/" + id);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertProgresso(response.getBody(), 80, 120, 150);
    }

    @Test
    void deveDevolverProgressoNuloQuandoObjetivoNaoTemItens() {
        UUID id = criar("Vazio", null);

        ResponseEntity<Map> response = get("/objetivos/" + id);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertProgresso(response.getBody(), null, null, null);
    }

    @Test
    void listagemTrazProgressoNuloECemPorCento() {
        UUID vazio = criar("Vazio", hoje.plusDays(1));
        UUID completo = criar("Completo", hoje.plusDays(10));
        UUID feita = criarTarefa("Feita", 60, List.of(completo));
        finalizar(feita);

        ResponseEntity<Map> response = get("/objetivos");

        assertThat(response.getStatusCode()).isEqualTo(OK);
        List<Map<String, Object>> content = content(response);
        assertThat(content).extracting(o -> o.get("id"))
                .containsExactly(vazio.toString(), completo.toString());
        assertProgresso(content.get(0), null, null, null);
        assertProgresso(content.get(1), 100, 60, 60);
    }

    @Test
    void deveSomarTarefaUmaVezQuandoDiretaEHerdadaPeloProjeto() {
        UUID id = criar("Dedupe", null);
        UUID projetoId = criarProjeto("P", List.of(id));
        UUID tarefaId = criarTarefa("Nos dois", 90, projetoId, List.of(id));
        finalizar(tarefaId);

        ResponseEntity<Map> response = get("/objetivos/" + id);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertProgresso(response.getBody(), 100, 90, 90);
    }

    @Test
    void listagemNaoMostraObjetivosDeOutroUsuario() {
        String tokenOutro = cadastrarELogar("outro-" + UUID.randomUUID() + "@email.com");
        restTemplate.exchange("/objetivos", HttpMethod.POST,
                autenticadoJson(tokenOutro, Map.of("titulo", "Do outro")), Map.class);
        UUID meu = criar("Meu", null);

        List<Map<String, Object>> content = content(get("/objetivos"));

        assertThat(content).extracting(o -> o.get("id")).containsExactly(meu.toString());
    }

    @Test
    void patchSoComTituloMantemDescricaoEPrazo() {
        String prazo = hoje.plusDays(30).toString();
        UUID id = id(post("/objetivos", Map.of("titulo", "Antigo", "descricao", "detalhe", "prazo", prazo)));

        ResponseEntity<Map> response = patch(id, Map.of("titulo", "Novo"));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("titulo")).isEqualTo("Novo");
        assertThat(response.getBody().get("descricao")).isEqualTo("detalhe");
        assertThat(response.getBody().get("prazo")).isEqualTo(prazo);
    }

    @Test
    void patchComPrazoNuloRemovePrazo() {
        UUID id = criar("Com prazo", hoje.plusDays(10));
        Map<String, Object> body = new HashMap<>();
        body.put("prazo", null);

        ResponseEntity<Map> response = patch(id, body);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("prazo")).isNull();
        assertThat(jdbcTemplate.queryForObject("select prazo from objetivo where id = ?", Date.class, id)).isNull();
    }

    @Test
    void patchEmObjetivoConcluidoMantemStatusEData() {
        UUID id = criar("Meta", null);
        post("/objetivos/" + id + "/concluir", null);
        Timestamp concluidoEm = dataNoBanco(id, "concluido_em");

        ResponseEntity<Map> response = patch(id, Map.of("titulo", "Alvo batido"));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("titulo")).isEqualTo("Alvo batido");
        assertThat(response.getBody().get("status")).isEqualTo("CONCLUIDO");
        assertThat(response.getBody().get("concluidoEm")).isNotNull();
        assertThat(dataNoBanco(id, "concluido_em")).isEqualTo(concluidoEm);
    }

    @Test
    void patchComTituloEmBrancoRetorna400SemAlterar() {
        UUID id = criar("Original", null);

        ResponseEntity<Map> response = patch(id, Map.of("titulo", "   "));

        assertProblema(response, BAD_REQUEST, "Dados inválidos");
        assertThat(propriedadesComErro(response)).contains("titulo");
        assertThat(tituloNoBanco(id)).isEqualTo("Original");
    }

    @Test
    void patchComPrazoMalformadoRetorna400SemAlterar() {
        UUID id = criar("Original", hoje.plusDays(5));

        ResponseEntity<Map> response = patch(id, Map.of("prazo", "amanhã"));

        assertProblema(response, BAD_REQUEST, "Requisição inválida");
        assertThat(prazoNoBanco(id)).isEqualTo(hoje.plusDays(5));
    }

    @Test
    void patchReenviandoMesmoPrazoVencidoAceitaEdicao() {
        UUID id = criar("Vencido", null);
        LocalDate vencido = hoje.minusDays(5);
        jdbcTemplate.update("update objetivo set prazo = ? where id = ?", Date.valueOf(vencido), id);

        ResponseEntity<Map> response = patch(id, Map.of("titulo", "Corrigido", "prazo", vencido.toString()));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("titulo")).isEqualTo("Corrigido");
        assertThat(response.getBody().get("prazo")).isEqualTo(vencido.toString());
    }

    @Test
    void patchTrocandoParaOutroPrazoNoPassadoRetorna400SemAlterar() {
        UUID id = criar("Vencido", null);
        LocalDate vencido = hoje.minusDays(5);
        jdbcTemplate.update("update objetivo set prazo = ? where id = ?", Date.valueOf(vencido), id);

        ResponseEntity<Map> response = patch(id, Map.of("titulo", "Outro", "prazo", hoje.minusDays(1).toString()));

        assertProblema(response, BAD_REQUEST, "Prazo inválido");
        assertThat(prazoNoBanco(id)).isEqualTo(vencido);
        assertThat(tituloNoBanco(id)).isEqualTo("Vencido");
    }

    @Test
    void deveConcluirObjetivoAtivo() {
        UUID id = criar("Meta", null);

        ResponseEntity<Map> response = post("/objetivos/" + id + "/concluir", null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("status")).isEqualTo("CONCLUIDO");
        assertThat(response.getBody().get("concluidoEm")).isNotNull();
        assertThat(response.getBody().get("arquivadoEm")).isNull();
    }

    @Test
    void deveRetornar409AoConcluirDuasVezesSemMudarData() {
        UUID id = criar("Meta", null);
        post("/objetivos/" + id + "/concluir", null);
        Timestamp antes = dataNoBanco(id, "concluido_em");

        ResponseEntity<Map> response = post("/objetivos/" + id + "/concluir", null);

        assertProblema(response, CONFLICT, "Meta já concluída");
        assertThat(response.getBody().get("detail")).isEqualTo("A meta informada já está concluída.");
        assertThat(dataNoBanco(id, "concluido_em")).isEqualTo(antes);
    }

    @Test
    void deveRetornar409AoConcluirObjetivoArquivado() {
        UUID id = criar("Meta", null);
        post("/objetivos/" + id + "/arquivar", null);

        ResponseEntity<Map> response = post("/objetivos/" + id + "/concluir", null);

        assertProblema(response, CONFLICT, "Meta arquivada");
        assertThat(statusNoBanco(id)).isEqualTo("ARQUIVADO");
        assertThat(dataNoBanco(id, "concluido_em")).isNull();
    }

    @Test
    void deveArquivarObjetivoAtivoSemDataDeConclusao() {
        UUID id = criar("Meta", null);

        ResponseEntity<Map> response = post("/objetivos/" + id + "/arquivar", null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("status")).isEqualTo("ARQUIVADO");
        assertThat(response.getBody().get("arquivadoEm")).isNotNull();
        assertThat(response.getBody().get("concluidoEm")).isNull();
    }

    @Test
    void deveArquivarConcluidoMantendoDataDeConclusao() {
        UUID id = criar("Meta", null);
        post("/objetivos/" + id + "/concluir", null);
        Timestamp concluidoEm = dataNoBanco(id, "concluido_em");

        ResponseEntity<Map> response = post("/objetivos/" + id + "/arquivar", null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("status")).isEqualTo("ARQUIVADO");
        assertThat(response.getBody().get("concluidoEm")).isNotNull();
        assertThat(response.getBody().get("arquivadoEm")).isNotNull();
        assertThat(dataNoBanco(id, "concluido_em")).isEqualTo(concluidoEm);
    }

    @Test
    void deveRetornar409AoArquivarDuasVezesSemMudarData() {
        UUID id = criar("Meta", null);
        post("/objetivos/" + id + "/arquivar", null);
        Timestamp antes = dataNoBanco(id, "arquivado_em");

        ResponseEntity<Map> response = post("/objetivos/" + id + "/arquivar", null);

        assertProblema(response, CONFLICT, "Meta já arquivada");
        assertThat(dataNoBanco(id, "arquivado_em")).isEqualTo(antes);
    }

    @Test
    void deveReabrirConcluido() {
        UUID id = criar("Meta", null);
        post("/objetivos/" + id + "/concluir", null);

        ResponseEntity<Map> response = post("/objetivos/" + id + "/reabrir", null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("status")).isEqualTo("ATIVO");
        assertThat(response.getBody().get("concluidoEm")).isNull();
    }

    @Test
    void deveReabrirArquivadoQueFoiConcluidoLimpandoAsDuasDatas() {
        UUID id = criar("Meta", null);
        post("/objetivos/" + id + "/concluir", null);
        post("/objetivos/" + id + "/arquivar", null);

        ResponseEntity<Map> response = post("/objetivos/" + id + "/reabrir", null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("status")).isEqualTo("ATIVO");
        assertThat(response.getBody().get("concluidoEm")).isNull();
        assertThat(response.getBody().get("arquivadoEm")).isNull();
        assertThat(dataNoBanco(id, "concluido_em")).isNull();
        assertThat(dataNoBanco(id, "arquivado_em")).isNull();
    }

    @Test
    void deveRetornar409AoReabrirObjetivoAtivo() {
        UUID id = criar("Meta", null);

        ResponseEntity<Map> response = post("/objetivos/" + id + "/reabrir", null);

        assertProblema(response, CONFLICT, "Meta já ativa");
        assertThat(statusNoBanco(id)).isEqualTo("ATIVO");
    }

    @Test
    void listagemPadraoTrazSoAtivosOrdenadosPorPrazoComSemPrazoNoFim() {
        UUID semPrazo = criar("Sem prazo", null);
        UUID longe = criar("Longe", hoje.plusDays(40));
        UUID perto = criar("Perto", hoje.plusDays(3));
        UUID concluido = criar("Concluído", null);
        post("/objetivos/" + concluido + "/concluir", null);
        UUID arquivado = criar("Arquivado", null);
        post("/objetivos/" + arquivado + "/arquivar", null);

        ResponseEntity<Map> response = get("/objetivos");

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(content(response)).extracting(o -> o.get("id"))
                .containsExactly(perto.toString(), longe.toString(), semPrazo.toString());
    }

    @Test
    void listagemDeConcluidosTrazMaisRecentePrimeiro() {
        UUID antigo = criar("Antigo", null);
        UUID recente = criar("Recente", null);
        post("/objetivos/" + antigo + "/concluir", null);
        post("/objetivos/" + recente + "/concluir", null);
        jdbcTemplate.update("update objetivo set concluido_em = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(86_400)), antigo);

        ResponseEntity<Map> response = get("/objetivos?status=CONCLUIDO");

        assertThat(content(response)).extracting(o -> o.get("id"))
                .containsExactly(recente.toString(), antigo.toString());
    }

    @Test
    void listagemDeEncerradosJuntosOrdenaPelaDataDeEncerramento() {
        UUID concluidoAntigo = criar("Concluído antigo", null);
        UUID arquivadoDireto = criar("Arquivado direto", null);
        UUID concluidoEArquivado = criar("Concluído e depois arquivado", null);
        UUID ativo = criar("Ainda ativo", null);
        post("/objetivos/" + concluidoAntigo + "/concluir", null);
        post("/objetivos/" + arquivadoDireto + "/arquivar", null);
        post("/objetivos/" + concluidoEArquivado + "/concluir", null);
        post("/objetivos/" + concluidoEArquivado + "/arquivar", null);
        Instant base = Instant.now();
        definirEncerramento(concluidoAntigo, "concluido_em", base.minusSeconds(10 * 86_400));
        definirEncerramento(arquivadoDireto, "arquivado_em", base.minusSeconds(5 * 86_400));
        definirEncerramento(concluidoEArquivado, "concluido_em", base.minusSeconds(15 * 86_400));
        definirEncerramento(concluidoEArquivado, "arquivado_em", base.minusSeconds(1 * 86_400));

        ResponseEntity<Map> response = get("/objetivos?status=CONCLUIDO&status=ARQUIVADO");

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(content(response)).extracting(o -> o.get("id"))
                .containsExactly(arquivadoDireto.toString(), concluidoAntigo.toString(),
                        concluidoEArquivado.toString())
                .doesNotContain(ativo.toString());
    }

    @Test
    void listagemDeArquivadosOrdenaConcluidoEDepoisArquivadoPelaDataDeConclusao() {
        UUID concluidoEArquivado = criar("Concluído e depois arquivado", null);
        UUID arquivadoDireto = criar("Arquivado direto", null);
        post("/objetivos/" + concluidoEArquivado + "/concluir", null);
        post("/objetivos/" + concluidoEArquivado + "/arquivar", null);
        post("/objetivos/" + arquivadoDireto + "/arquivar", null);
        Instant base = Instant.now();
        definirEncerramento(concluidoEArquivado, "concluido_em", base.minusSeconds(20 * 86_400));
        definirEncerramento(concluidoEArquivado, "arquivado_em", base.minusSeconds(86_400));
        definirEncerramento(arquivadoDireto, "arquivado_em", base.minusSeconds(12 * 86_400));

        ResponseEntity<Map> response = get("/objetivos?status=ARQUIVADO");

        assertThat(content(response)).extracting(o -> o.get("id"))
                .containsExactly(arquivadoDireto.toString(), concluidoEArquivado.toString());
    }

    @Test
    void encerradoEmDeveSerGeradoPeloBancoComConclusaoOuArquivamento() {
        UUID direto = criar("Arquivado direto", null);
        UUID ambos = criar("Concluído e arquivado", null);
        UUID ativo = criar("Ativo", null);
        post("/objetivos/" + direto + "/arquivar", null);
        post("/objetivos/" + ambos + "/concluir", null);
        post("/objetivos/" + ambos + "/arquivar", null);

        assertThat(dataNoBanco(direto, "encerrado_em")).isEqualTo(dataNoBanco(direto, "arquivado_em"));
        assertThat(dataNoBanco(ambos, "encerrado_em")).isEqualTo(dataNoBanco(ambos, "concluido_em"));
        assertThat(dataNoBanco(ativo, "encerrado_em")).isNull();
    }

    @Test
    void reabrirObjetivoEncerradoLimpaOEncerramentoEOTiraDaLista() {
        UUID id = criar("Vai e volta", null);
        post("/objetivos/" + id + "/concluir", null);
        assertThat(content(get("/objetivos?status=CONCLUIDO&status=ARQUIVADO"))).hasSize(1);

        post("/objetivos/" + id + "/reabrir", null);

        assertThat(dataNoBanco(id, "encerrado_em")).isNull();
        assertThat(content(get("/objetivos?status=CONCLUIDO&status=ARQUIVADO"))).isEmpty();
    }

    @Test
    void listagemComStatusRepetidoIgualRetornaOMesmoQueUmSo() {
        UUID id = criar("Concluído", null);
        post("/objetivos/" + id + "/concluir", null);

        ResponseEntity<Map> response = get("/objetivos?status=CONCLUIDO&status=CONCLUIDO");

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(content(response)).extracting(o -> o.get("id")).containsExactly(id.toString());
    }

    @Test
    void listagemComAtivoJuntoComEncerradoRetorna400SemListar() {
        UUID id = criar("Concluído", null);
        post("/objetivos/" + id + "/concluir", null);

        assertProblema(get("/objetivos?status=ATIVO&status=CONCLUIDO"),
                BAD_REQUEST, "Combinação de status inválida");
        assertProblema(get("/objetivos?status=ARQUIVADO&status=ATIVO"),
                BAD_REQUEST, "Combinação de status inválida");
        assertThat(statusNoBanco(id)).isEqualTo("CONCLUIDO");
    }

    @Test
    void listagemComUmStatusInvalidoEntreOsValidosRetorna400() {
        assertProblema(get("/objetivos?status=CONCLUIDO&status=PAUSADO"), BAD_REQUEST, "Parâmetro inválido");
    }

    @Test
    void listagemDeEncerradosNaoTrazObjetivosDeOutroUsuario() {
        String tokenOutro = cadastrarELogar("outro-encerrados-" + UUID.randomUUID() + "@email.com");
        ResponseEntity<Map> criado = restTemplate.exchange("/objetivos", HttpMethod.POST,
                autenticadoJson(tokenOutro, Map.of("titulo", "Do outro")), Map.class);
        UUID doOutro = id(criado);
        restTemplate.exchange("/objetivos/" + doOutro + "/concluir", HttpMethod.POST,
                autenticadoJson(tokenOutro, null), Map.class);
        UUID meu = criar("Meu", null);
        post("/objetivos/" + meu + "/arquivar", null);

        ResponseEntity<Map> response = get("/objetivos?status=CONCLUIDO&status=ARQUIVADO");

        assertThat(content(response)).extracting(o -> o.get("id")).containsExactly(meu.toString());
    }

    @Test
    void deveRetornar401AoListarEncerradosSemToken() {
        ResponseEntity<Map> response = restTemplate.getForEntity(
                "/objetivos?status=CONCLUIDO&status=ARQUIVADO", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listagemDeArquivadosVaziaRetornaPaginaVazia() {
        criar("Ativo", null);

        ResponseEntity<Map> response = get("/objetivos?status=ARQUIVADO");

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(content(response)).isEmpty();
        Map<String, Object> page = (Map<String, Object>) response.getBody().get("page");
        assertThat(page.get("totalElements")).isEqualTo(0);
    }

    @Test
    void listagemComStatusInvalidoRetorna400() {
        ResponseEntity<Map> response = get("/objetivos?status=PAUSADO");

        assertProblema(response, BAD_REQUEST, "Parâmetro inválido");
    }


    // ---------- período da meta (#315) ----------

    @Test
    void deveCriarMetaComInicioNoPassado() {
        ResponseEntity<Map> response = post("/objetivos", Map.of(
                "titulo", "Ano", "inicio", hoje.minusDays(60).toString(), "prazo", hoje.plusDays(30).toString()));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody().get("inicio")).isEqualTo(hoje.minusDays(60).toString());
        assertThat(response.getBody().get("prazo")).isEqualTo(hoje.plusDays(30).toString());
    }

    @Test
    void deveAceitarInicioIgualAoPrazo() {
        ResponseEntity<Map> response = post("/objetivos",
                Map.of("titulo", "Um dia", "inicio", hoje.toString(), "prazo", hoje.toString()));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
    }

    @Test
    void deveRetornar400QuandoInicioDepoisDoPrazoSemCriar() {
        ResponseEntity<Map> response = post("/objetivos", Map.of(
                "titulo", "Invertida",
                "inicio", hoje.plusDays(2).toString(),
                "prazo", hoje.plusDays(1).toString()));

        assertProblema(response, BAD_REQUEST, "Período inválido");
        assertThat(totalObjetivos()).isZero();
    }

    @Test
    void deveRetornar400QuandoEdicaoDeSoInicioInverteOPeriodoSemAlterar() {
        UUID id = criar("Original", hoje.plusDays(10));

        ResponseEntity<Map> response = patch(id, Map.of("titulo", "Outro", "inicio", hoje.plusDays(11).toString()));

        assertProblema(response, BAD_REQUEST, "Período inválido");
        assertThat(tituloNoBanco(id)).isEqualTo("Original");
        assertThat(inicioNoBanco(id)).isNull();
    }

    @Test
    void deveRetornar400QuandoEdicaoDeSoPrazoFicaAntesDoInicioSemAlterar() {
        UUID id = criar("Original", null);
        patch(id, Map.of("inicio", hoje.plusDays(5).toString()));

        ResponseEntity<Map> response = patch(id, Map.of("prazo", hoje.plusDays(4).toString()));

        assertProblema(response, BAD_REQUEST, "Período inválido");
        assertThat(prazoNoBanco(id)).isNull();
    }

    @Test
    void deveManterInicioAusenteNaEdicaoERemoverComNullExplicito() {
        UUID id = criar("Meta", hoje.plusDays(10));
        patch(id, Map.of("inicio", hoje.minusDays(1).toString()));

        ResponseEntity<Map> soTitulo = patch(id, Map.of("titulo", "Novo"));
        Map<String, Object> semInicio = new HashMap<>();
        semInicio.put("inicio", null);
        ResponseEntity<Map> removido = patch(id, semInicio);

        assertThat(soTitulo.getBody().get("inicio")).isEqualTo(hoje.minusDays(1).toString());
        assertThat(removido.getStatusCode()).isEqualTo(OK);
        assertThat(removido.getBody().get("inicio")).isNull();
        assertThat(removido.getBody().get("prazo")).isEqualTo(hoje.plusDays(10).toString());
        assertThat(inicioNoBanco(id)).isNull();
    }

    @Test
    void deveOcultarProgressoDeMetaNaoIniciada() {
        UUID id = criar("Futura", null);
        finalizar(criarTarefa("Feita", 30, List.of(id)));
        patch(id, Map.of("inicio", hoje.plusDays(1).toString()));

        ResponseEntity<Map> detalhe = get("/objetivos/" + id);
        ResponseEntity<Map> evolucao = get("/objetivos/" + id + "/evolucao");

        assertProgresso(detalhe.getBody(), null, null, null);
        assertThat(evolucao.getBody().get("antesDoHistorico")).isEqualTo(0);
        assertThat((List<?>) evolucao.getBody().get("pontos")).isEmpty();
    }

    // ---------- filtro por ano e sem data (#315) ----------

    @Test
    void deveListarNoAnoSoOsPeriodosQueOTocam() {
        inserirMeta("cruza", "2026-12-01", "2027-01-31", "2026-11-10T12:00:00Z", null);
        inserirMeta("termina antes", null, "2026-12-31", "2026-01-10T12:00:00Z", null);
        inserirMeta("comeca depois", "2028-01-01", null, "2026-11-10T12:00:00Z", null);

        assertThat(titulos("?ano=2027")).containsExactly("cruza");
        assertThat(titulos("?ano=2026")).containsExactly("termina antes", "cruza");
        assertThat(titulos("?ano=2028")).containsExactly("comeca depois");
    }

    @Test
    void deveComecarNaCriacaoOuNoPrazoQuandoSemInicio() {
        inserirMeta("so prazo", null, "2027-06-30", "2026-11-10T12:00:00Z", null);
        inserirMeta("prazo antes da criacao", null, "2024-06-30", "2026-11-10T12:00:00Z", null);

        assertThat(titulos("?ano=2025")).isEmpty();
        assertThat(titulos("?ano=2026")).containsExactly("so prazo");
        assertThat(titulos("?ano=2027")).containsExactly("so prazo");
        assertThat(titulos("?ano=2024")).containsExactly("prazo antes da criacao");
    }

    @Test
    void deveUsarViradaDoAnoEmBrtNaCriacaoENoEncerramento() {
        // 01/01/2027 02:30Z ainda é 31/12/2026 em BRT.
        inserirMeta("criada na vespera", null, "2027-05-01", "2027-01-01T02:30:00Z", null);
        inserirMeta("encerrada na vespera", "2026-03-01", null, "2026-03-01T12:00:00Z", "2027-01-01T02:30:00Z");
        inserirMeta("encerrada na virada", "2026-03-01", null, "2026-03-01T12:00:00Z", "2027-01-01T03:00:00Z");

        assertThat(titulos("?ano=2026")).containsExactly("criada na vespera");
        assertThat(titulos("?ano=2027&status=CONCLUIDO")).containsExactly("encerrada na virada");
    }

    @Test
    void deveSeguirAbertaQuandoAtivaSemPrazo() {
        inserirMeta("so inicio", "2027-05-01", null, "2026-11-10T12:00:00Z", null);

        assertThat(titulos("?ano=2028")).containsExactly("so inicio");
        assertThat(titulos("?ano=2026")).isEmpty();
    }

    @Test
    void deveListarSoMetasSemDataComSemPeriodo() {
        inserirMeta("sem data", null, null, "2026-11-10T12:00:00Z", null);
        inserirMeta("so inicio", "2027-05-01", null, "2026-11-10T12:00:00Z", null);
        inserirMeta("so prazo", null, "2027-05-01", "2026-11-10T12:00:00Z", null);

        assertThat(titulos("?semPeriodo=true")).containsExactly("sem data");
        assertThat(titulos("")).containsExactlyInAnyOrder("sem data", "so inicio", "so prazo");
        assertThat(titulos("?ano=2027")).containsExactlyInAnyOrder("so inicio", "so prazo");
    }

    @Test
    void deveCombinarAnoComStatusEPaginacao() {
        inserirMeta("a", "2027-01-01", "2027-02-01", "2026-11-10T12:00:00Z", null);
        inserirMeta("b", "2027-01-01", "2027-03-01", "2026-11-10T12:00:00Z", null);
        inserirMeta("feita", "2027-01-01", "2027-03-01", "2026-11-10T12:00:00Z", "2027-02-01T12:00:00Z");

        ResponseEntity<Map> pagina = get("/objetivos?ano=2027&size=1&page=1");

        assertThat(content(pagina)).extracting(m -> m.get("titulo")).containsExactly("b");
        assertThat(((Map<?, ?>) pagina.getBody().get("page")).get("totalElements")).isEqualTo(2);
        assertThat(titulos("?ano=2027&status=CONCLUIDO")).containsExactly("feita");
    }

    @Test
    void deveRetornar400QuandoAnoForaDoIntervaloOuJuntoDeSemPeriodo() {
        assertProblema(get("/objetivos?ano=1999"), BAD_REQUEST, "Filtro de período inválido");
        assertProblema(get("/objetivos?ano=2101"), BAD_REQUEST, "Filtro de período inválido");
        assertProblema(get("/objetivos?ano=2027&semPeriodo=true"), BAD_REQUEST, "Filtro de período inválido");
        assertThat(get("/objetivos?ano=2000").getStatusCode()).isEqualTo(OK);
        assertThat(get("/objetivos?ano=2100&semPeriodo=false").getStatusCode()).isEqualTo(OK);
    }

    @Test
    void naoDeveListarNoAnoMetasDeOutroUsuario() {
        String tokenOutro = cadastrarELogar("outro-ano-" + UUID.randomUUID() + "@email.com");
        restTemplate.exchange("/objetivos", HttpMethod.POST,
                autenticadoJson(tokenOutro, Map.of("titulo", "Do outro", "inicio", "2027-01-01")), Map.class);
        inserirMeta("minha", "2027-01-01", null, "2026-11-10T12:00:00Z", null);

        assertThat(titulos("?ano=2027")).containsExactly("minha");
    }


    // ---------- alvo da meta (#316) ----------

    @Test
    void deveCriarMetaComAlvoManualEAvancoZero() {
        ResponseEntity<Map> response = post("/objetivos",
                Map.of("titulo", "Ler mais", "alvo", Map.of("valor", 12, "unidade", "  livros ")));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        Map<String, Object> alvo = alvo(response);
        assertThat(alvo).containsEntry("valor", 12).containsEntry("unidade", "livros")
                .containsEntry("fonte", "MANUAL").containsEntry("avanco", 0).containsEntry("percentual", 0);
        assertThat(alvoNoBanco(id(response))).containsEntry("alvo_valor", 12).containsEntry("alvo_unidade", "livros");
    }

    @Test
    void deveRetornar400QuandoValorDoAlvoForaDoIntervaloOuNaoInteiroSemCriar() {
        for (Object valor : new Object[] {0, -1, 10_000_001, 1.5, 10_000_000_000L, "12"}) {
            ResponseEntity<Map> response = post("/objetivos",
                    Map.of("titulo", "Ler", "alvo", Map.of("valor", valor, "unidade", "livros")));

            assertProblema(response, BAD_REQUEST, "Alvo inválido");
        }
        assertThat(totalObjetivos()).isZero();
    }

    @Test
    void deveRetornar400QuandoAlvoSemUnidadeValidaOuSemValorSemCriar() {
        for (Map<String, Object> alvo : List.<Map<String, Object>>of(
                Map.of("valor", 12),
                Map.of("valor", 12, "unidade", "   "),
                Map.of("valor", 12, "unidade", "u".repeat(31)),
                Map.of("unidade", "livros"),
                Map.of("valor", 12, "unidade", "livros", "habitoId", UUID.randomUUID().toString()))) {
            assertProblema(post("/objetivos", Map.of("titulo", "Ler", "alvo", alvo)), BAD_REQUEST, "Alvo inválido");
        }
        assertThat(totalObjetivos()).isZero();
    }

    @Test
    void deveAceitarLimitesDoAlvo() {
        ResponseEntity<Map> response = post("/objetivos", Map.of(
                "titulo", "Limites", "alvo", Map.of("valor", 10_000_000, "unidade", "u".repeat(30))));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
    }

    @Test
    void deveManterSubstituirERemoverOAlvoNaEdicao() {
        UUID id = id(post("/objetivos", Map.of("titulo", "Ler", "alvo", Map.of("valor", 12, "unidade", "livros"))));

        ResponseEntity<Map> soTitulo = patch(id, Map.of("titulo", "Ler muito"));
        ResponseEntity<Map> substituido = patch(id, Map.of("alvo", Map.of("valor", 500, "unidade", "páginas")));
        Map<String, Object> semAlvo = new HashMap<>();
        semAlvo.put("alvo", null);
        ResponseEntity<Map> removido = patch(id, semAlvo);

        assertThat(alvo(soTitulo)).containsEntry("valor", 12).containsEntry("unidade", "livros");
        assertThat(alvo(substituido)).containsEntry("valor", 500).containsEntry("unidade", "páginas");
        assertThat(removido.getStatusCode()).isEqualTo(OK);
        assertThat(removido.getBody().get("alvo")).isNull();
        assertThat(alvoNoBanco(id)).containsEntry("alvo_valor", null).containsEntry("alvo_unidade", null);
    }

    @Test
    void deveRetornar400QuandoAlvoInvalidoNaEdicaoSemAlterarTituloNemAlvo() {
        UUID id = id(post("/objetivos", Map.of("titulo", "Ler", "alvo", Map.of("valor", 12, "unidade", "livros"))));

        ResponseEntity<Map> response = patch(id, Map.of("titulo", "Outro", "alvo", Map.of("valor", 0, "unidade", "x")));

        assertProblema(response, BAD_REQUEST, "Alvo inválido");
        assertThat(tituloNoBanco(id)).isEqualTo("Ler");
        assertThat(alvoNoBanco(id)).containsEntry("alvo_valor", 12).containsEntry("alvo_unidade", "livros");
    }

    @Test
    void deveDevolverAlvoNuloEmMetaSemAlvoENaoAlterarAlvoDeOutroUsuario() {
        String tokenOutro = cadastrarELogar("outro-alvo-" + UUID.randomUUID() + "@email.com");
        UUID doOutro = id(restTemplate.exchange("/objetivos", HttpMethod.POST, autenticadoJson(tokenOutro,
                Map.of("titulo", "Do outro", "alvo", Map.of("valor", 3, "unidade", "km"))), Map.class));

        ResponseEntity<Map> invasao = patch(doOutro, Map.of("alvo", Map.of("valor", 9, "unidade", "x")));
        ResponseEntity<Map> minha = post("/objetivos", Map.of("titulo", "Sem alvo"));

        assertProblema(invasao, NOT_FOUND, "Meta não encontrada");
        assertThat(alvoNoBanco(doOutro)).containsEntry("alvo_valor", 3);
        assertThat(minha.getBody()).containsKey("alvo");
        assertThat(minha.getBody().get("alvo")).isNull();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> alvo(ResponseEntity<Map> response) {
        return (Map<String, Object>) response.getBody().get("alvo");
    }

    private Map<String, Object> alvoNoBanco(UUID id) {
        return jdbcTemplate.queryForMap("select alvo_valor, alvo_unidade from objetivo where id = ?", id);
    }

    private void inserirMeta(String titulo, String inicio, String prazo, String criadaEm, String concluidaEm) {
        jdbcTemplate.update("""
                insert into objetivo (id, usuario_id, titulo, inicio, prazo, status, concluido_em, created_at, updated_at)
                values (?, ?, ?, ?::date, ?::date, ?, ?::timestamptz, ?::timestamptz, now())
                """, UUID.randomUUID(), usuarioId, titulo, inicio, prazo,
                concluidaEm == null ? "ATIVO" : "CONCLUIDO", concluidaEm, criadaEm);
    }

    private List<Object> titulos(String query) {
        ResponseEntity<Map> response = get("/objetivos" + query);
        assertThat(response.getStatusCode()).isEqualTo(OK);
        return content(response).stream().map(m -> m.get("titulo")).toList();
    }

    private LocalDate inicioNoBanco(UUID id) {
        Date inicio = jdbcTemplate.queryForObject("select inicio from objetivo where id = ?", Date.class, id);
        return inicio == null ? null : inicio.toLocalDate();
    }

    private String cadastrarELogar(String email) {
        assertThat(restTemplate.postForEntity(
                "/usuarios",
                json(Map.of("nome", "Dono Objetivo", "email", email, "senha", SENHA)),
                Map.class).getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity(
                "/auth/login", json(Map.of("email", email, "senha", SENHA)), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        return login.getBody().get("accessToken").toString();
    }

    private UUID criar(String titulo, LocalDate prazo) {
        Map<String, Object> body = new HashMap<>();
        body.put("titulo", titulo);
        if (prazo != null) {
            body.put("prazo", prazo.toString());
        }
        ResponseEntity<Map> response = post("/objetivos", body);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return id(response);
    }

    private UUID criarTarefa(String titulo, int duracaoMinutos, List<UUID> objetivoIds) {
        return criarTarefa(titulo, duracaoMinutos, null, objetivoIds);
    }

    private UUID criarTarefa(String titulo, int duracaoMinutos, UUID projetoId, List<UUID> objetivoIds) {
        Map<String, Object> body = new HashMap<>();
        body.put("titulo", titulo);
        body.put("duracaoMinutos", duracaoMinutos);
        if (projetoId != null) {
            body.put("projetoId", projetoId.toString());
        }
        if (objetivoIds != null && !objetivoIds.isEmpty()) {
            body.put("objetivoIds", objetivoIds.stream().map(UUID::toString).toList());
        }
        ResponseEntity<Map> response = post("/tarefas", body);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return id(response);
    }

    private UUID criarProjeto(String nome, List<UUID> objetivoIds) {
        Map<String, Object> body = new HashMap<>();
        body.put("nome", nome);
        if (objetivoIds != null && !objetivoIds.isEmpty()) {
            body.put("objetivoIds", objetivoIds.stream().map(UUID::toString).toList());
        }
        ResponseEntity<Map> response = post("/projetos", body);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return id(response);
    }

    private void finalizar(UUID tarefaId) {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/tarefas/" + tarefaId,
                HttpMethod.PATCH,
                autenticadoJson(accessToken, Map.of("status", "FINALIZADA")),
                Map.class);
        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("status")).isEqualTo("FINALIZADA");
    }

    private ResponseEntity<Map> post(String path, Object body) {
        return restTemplate.exchange(path, HttpMethod.POST, autenticadoJson(accessToken, body), Map.class);
    }

    private ResponseEntity<Map> patch(UUID id, Object body) {
        return restTemplate.exchange(
                "/objetivos/" + id, HttpMethod.PATCH, autenticadoJson(accessToken, body), Map.class);
    }

    private ResponseEntity<Map> get(String path) {
        return restTemplate.exchange(path, HttpMethod.GET, autenticadoJson(accessToken, null), Map.class);
    }

    private void definirEncerramento(UUID id, String coluna, Instant instante) {
        jdbcTemplate.update("update objetivo set " + coluna + " = ? where id = ?", Timestamp.from(instante), id);
    }

    private int totalObjetivos() {
        return jdbcTemplate.queryForObject(
                "select count(*) from objetivo where usuario_id = ?", Integer.class, usuarioId);
    }

    private String tituloNoBanco(UUID id) {
        return jdbcTemplate.queryForObject("select titulo from objetivo where id = ?", String.class, id);
    }

    private String statusNoBanco(UUID id) {
        return jdbcTemplate.queryForObject("select status from objetivo where id = ?", String.class, id);
    }

    private LocalDate prazoNoBanco(UUID id) {
        Date prazo = jdbcTemplate.queryForObject("select prazo from objetivo where id = ?", Date.class, id);
        return prazo == null ? null : prazo.toLocalDate();
    }

    private Timestamp dataNoBanco(UUID id, String coluna) {
        return jdbcTemplate.queryForObject(
                "select " + coluna + " from objetivo where id = ?", Timestamp.class, id);
    }

    private static UUID id(ResponseEntity<Map> response) {
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private static void assertProblema(ResponseEntity<Map> response, HttpStatus status, String title) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("title")).isEqualTo(title);
    }

    @SuppressWarnings("unchecked")
    private static void assertProgresso(
            Map<?, ?> body,
            Integer percentual,
            Integer minutosConcluidos,
            Integer minutosTotais
    ) {
        Object raw = body.get("progresso");
        if (percentual == null) {
            assertThat(raw).isNull();
            return;
        }
        assertThat(raw).isInstanceOf(Map.class);
        Map<String, Object> progresso = (Map<String, Object>) raw;
        assertThat(progresso).containsOnlyKeys("percentual", "minutosConcluidos", "minutosTotais");
        assertThat(((Number) progresso.get("percentual")).intValue()).isEqualTo(percentual);
        assertThat(((Number) progresso.get("minutosConcluidos")).intValue()).isEqualTo(minutosConcluidos);
        assertThat(((Number) progresso.get("minutosTotais")).intValue()).isEqualTo(minutosTotais);
    }

    @SuppressWarnings("unchecked")
    private static List<String> propriedadesComErro(ResponseEntity<Map> response) {
        List<Map<String, Object>> errors = (List<Map<String, Object>>) response.getBody().get("errors");
        return errors.stream().map(e -> e.get("property").toString()).toList();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> content(ResponseEntity<Map> response) {
        assertThat(response.getBody()).isNotNull();
        return (List<Map<String, Object>>) response.getBody().get("content");
    }

    private static HttpEntity<?> autenticadoJson(String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        return new HttpEntity<>(body, headers);
    }

    private static HttpEntity<?> json(Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }
}
