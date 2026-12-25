package com.controlerotina.tarefa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.auth.jwt.JwtService;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class TarefaLoteIT {

    private static final String SENHA = "Senha@123";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    JwtService jwtService;

    private String accessToken;

    @BeforeEach
    void cadastrarELogar() {
        String email = "lote-" + UUID.randomUUID() + "@email.com";
        restTemplate.postForEntity(
                "/usuarios", json(Map.of("nome", "Dono Lote", "email", email, "senha", SENHA)), Map.class);
        ResponseEntity<Map> login = restTemplate.postForEntity(
                "/auth/login", json(Map.of("email", email, "senha", SENHA)), Map.class);
        accessToken = login.getBody().get("accessToken").toString();
    }

    @Test
    void deveAlterarPrazoEmLotePorIds() {
        UUID a = criarTarefa("A");
        UUID b = criarTarefa("B");
        Instant novo = Instant.now().plus(5, ChronoUnit.DAYS);

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ALTERAR_PRAZO",
                "ids", List.of(a, b),
                "prazo", novo.toString()));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(aplicadas(response)).hasSize(2);
        assertThat(falhas(response)).isEmpty();
        assertThat(buscar(a).get("prazo")).isNotNull();
        assertThat(buscar(b).get("prazo")).isNotNull();
    }

    @Test
    void deveRemoverPrazoEmLote() {
        UUID a = criarTarefa("SemPrazo");

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ALTERAR_PRAZO",
                "ids", List.of(a),
                "semPrazo", true));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(buscar(a).get("prazo")).isNull();
    }

    @Test
    void deveAplicarLotePeloFiltro() {
        criarTarefa("FiltroA");
        criarTarefa("FiltroB");

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ALTERAR_PROJETO",
                "filtro", Map.of("semProjeto", true),
                "semProjeto", true));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(aplicadas(response).size()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void deveAdicionarTagSemRemoverAsExistentes() {
        UUID tarefa = criarTarefa("Tags");
        UUID antiga = criarTag("antiga");
        UUID nova = criarTag("nova");
        patchTags(tarefa, List.of(antiga));

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ADICIONAR_TAGS",
                "ids", List.of(tarefa),
                "tagIds", List.of(nova)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(tagsDe(tarefa)).containsExactlyInAnyOrder(antiga.toString(), nova.toString());
    }

    @Test
    void deveRemoverTagMantendoAsDemais() {
        UUID tarefa = criarTarefa("TagsRem");
        UUID antiga = criarTag("fica");
        UUID sai = criarTag("sai");
        patchTags(tarefa, List.of(antiga, sai));

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "REMOVER_TAGS",
                "ids", List.of(tarefa),
                "tagIds", List.of(sai)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(tagsDe(tarefa)).containsExactly(antiga.toString());
    }

    @Test
    void deveVincularERemoverProjeto() {
        UUID tarefa = criarTarefa("Proj");
        UUID projeto = criarProjeto("Casa");

        ResponseEntity<Map> vincular = lote(Map.of(
                "acao", "ALTERAR_PROJETO",
                "ids", List.of(tarefa),
                "projetoId", projeto));
        assertThat(vincular.getStatusCode()).isEqualTo(OK);
        assertThat(buscar(tarefa).get("projetoId")).isEqualTo(projeto.toString());

        ResponseEntity<Map> remover = lote(Map.of(
                "acao", "ALTERAR_PROJETO",
                "ids", List.of(tarefa),
                "semProjeto", true));
        assertThat(remover.getStatusCode()).isEqualTo(OK);
        assertThat(buscar(tarefa).get("projetoId")).isNull();
    }

    @Test
    void deveConcluirEmLoteESomarXp() {
        UUID a = criarTarefa("ConcA");
        UUID b = criarTarefa("ConcB");

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "CONCLUIR",
                "ids", List.of(a, b)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(aplicadas(response)).hasSize(2);
        assertThat(((Number) response.getBody().get("xpTotal")).intValue()).isGreaterThan(0);
        assertThat(buscar(a).get("status")).isEqualTo("FINALIZADA");
    }

    @Test
    void deveExcluirEmLoteEDevolverIdsParaDesfazer() {
        UUID a = criarTarefa("ExcA");
        UUID b = criarTarefa("ExcB");

        ResponseEntity<Map> response = lote(Map.of("acao", "EXCLUIR", "ids", List.of(a, b)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(idsExcluidos(response)).containsExactlyInAnyOrder(a.toString(), b.toString());
        assertThat(buscar(a).get("deletada")).isEqualTo(true);
    }

    @Test
    void deveExcluirPaiEFilhaSemFalhaEspuria() {
        UUID pai = criarTarefa("Pai");
        UUID filha = criarFilha(pai, "Filha");

        ResponseEntity<Map> response = lote(Map.of("acao", "EXCLUIR", "ids", List.of(filha, pai)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(falhas(response)).isEmpty();
        assertThat(idsExcluidos(response)).contains(pai.toString(), filha.toString());
    }

    @Test
    void deveRestaurarEmLoteInclusivePaiEFilha() {
        UUID pai = criarTarefa("PaiR");
        UUID filha = criarFilha(pai, "FilhaR");
        lote(Map.of("acao", "EXCLUIR", "ids", List.of(pai)));

        ResponseEntity<Map> response = lote(Map.of("acao", "RESTAURAR", "ids", List.of(filha, pai)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(falhas(response)).isEmpty();
        assertThat(buscar(pai).get("deletada")).isEqualTo(false);
        assertThat(buscar(filha).get("deletada")).isEqualTo(false);
    }

    @Test
    void deveAplicarValidasEReportarFalhaParcial() {
        UUID valida = criarTarefa("Valida");
        UUID inexistente = UUID.randomUUID();

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ALTERAR_PRAZO",
                "ids", List.of(valida, inexistente),
                "prazo", Instant.now().plus(3, ChronoUnit.DAYS).toString()));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(aplicadas(response)).hasSize(1);
        assertThat(falhas(response)).hasSize(1);
        assertThat(falhas(response).get(0).get("id")).isEqualTo(inexistente.toString());
        assertThat(falhas(response).get(0).get("motivo").toString()).contains("Tarefa não encontrada");
        assertThat(buscar(valida).get("prazo")).isNotNull();
    }

    @Test
    void naoDeveAlterarTarefaDeOutroUsuario() {
        UUID minha = criarTarefa("Minha");
        String outro = tokenDeOutro();
        UUID alheia = criarTarefaCom(outro, "Alheia");

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "EXCLUIR",
                "ids", List.of(minha, alheia)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(aplicadas(response)).hasSize(1);
        assertThat(falhas(response)).hasSize(1);
        assertThat(buscarCom(outro, alheia).get("deletada")).isEqualTo(false);
    }

    @Test
    void deveFalharItemComPrazoNoPassadoSemDesfazerOsDemais() {
        UUID ok = criarTarefa("OkPrazo");
        UUID tarde = criarTarefa("Tarde");
        Instant passado = Instant.now().minus(2, ChronoUnit.DAYS);

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ALTERAR_PRAZO",
                "ids", List.of(ok, tarde),
                "prazo", passado.toString()));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(falhas(response)).hasSize(2);
        assertThat(falhas(response).get(0).get("motivo").toString()).contains("Prazo inválido");
        assertThat(buscar(ok).get("prazo")).isNotNull();
    }

    @Test
    void deveFalharProjetoArquivadoSemAlterarVinculo() {
        UUID tarefa = criarTarefa("Arq");
        UUID projeto = criarProjeto("Velho");
        restTemplate.exchange("/projetos/" + projeto + "/arquivar", HttpMethod.POST, autenticado(), Map.class);

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ALTERAR_PROJETO",
                "ids", List.of(tarefa),
                "projetoId", projeto));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(falhas(response)).hasSize(1);
        assertThat(falhas(response).get(0).get("motivo").toString()).contains("Projeto arquivado");
        assertThat(buscar(tarefa).get("projetoId")).isNull();
    }

    @Test
    void deveFalharConclusaoDeTarefaJaFinalizada() {
        UUID tarefa = criarTarefa("JaFeita");
        lote(Map.of("acao", "CONCLUIR", "ids", List.of(tarefa)));

        ResponseEntity<Map> response = lote(Map.of("acao", "CONCLUIR", "ids", List.of(tarefa)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(falhas(response)).hasSize(1);
        assertThat(buscar(tarefa).get("status")).isEqualTo("FINALIZADA");
    }

    @Test
    void deveFalharConclusaoDePaiComSubtarefas() {
        UUID pai = criarTarefa("PaiConc");
        criarFilha(pai, "FilhaConc");

        ResponseEntity<Map> response = lote(Map.of("acao", "CONCLUIR", "ids", List.of(pai)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(falhas(response)).hasSize(1);
        assertThat(falhas(response).get(0).get("motivo").toString()).contains("Tarefa não elegível");
    }

    @Test
    void deveRetornar400QuandoPedidoSemSelecao() {
        ResponseEntity<Map> response = lote(Map.of("acao", "EXCLUIR"));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody().get("title")).isEqualTo("Lote inválido");
    }

    @Test
    void deveRetornar400QuandoIdsEFiltroJuntos() {
        UUID a = criarTarefa("Dup");
        ResponseEntity<Map> response = lote(Map.of(
                "acao", "EXCLUIR",
                "ids", List.of(a),
                "filtro", Map.of()));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody().get("title")).isEqualTo("Lote inválido");
        assertThat(buscar(a).get("deletada")).isEqualTo(false);
    }

    @Test
    void deveRetornar400QuandoPrazoESemPrazoJuntos() {
        UUID a = criarTarefa("PrazoDup");
        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ALTERAR_PRAZO",
                "ids", List.of(a),
                "prazo", Instant.now().plus(1, ChronoUnit.DAYS).toString(),
                "semPrazo", true));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody().get("title")).isEqualTo("Lote inválido");
    }

    @Test
    void deveRetornar400QuandoTagsVazias() {
        UUID a = criarTarefa("TagVazia");
        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ADICIONAR_TAGS",
                "ids", List.of(a),
                "tagIds", List.of()));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody().get("title")).isEqualTo("Lote inválido");
    }

    @Test
    void deveRetornar401SemToken() {
        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/tarefas/lote", json(Map.of("acao", "EXCLUIR", "ids", List.of(UUID.randomUUID()))), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void deveFalharTagDeOutroUsuario() {
        UUID tarefa = criarTarefa("TagAlheia");
        String outro = tokenDeOutro();
        UUID tagAlheia = criarTagCom(outro, "alheia");

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ADICIONAR_TAGS",
                "ids", List.of(tarefa),
                "tagIds", List.of(tagAlheia)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(falhas(response)).hasSize(1);
        assertThat(falhas(response).get(0).get("motivo").toString()).contains("Tag não encontrada");
        assertThat(tagsDe(tarefa)).isEmpty();
    }

    @Test
    void deveFalharRemoverTagDeOutroUsuario() {
        UUID tarefa = criarTarefa("RemTagAlheia");
        UUID minha = criarTag("minha");
        patchTags(tarefa, List.of(minha));
        String outro = tokenDeOutro();
        UUID tagAlheia = criarTagCom(outro, "alheiaRem");

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "REMOVER_TAGS",
                "ids", List.of(tarefa),
                "tagIds", List.of(tagAlheia)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(falhas(response)).hasSize(1);
        assertThat(falhas(response).get(0).get("motivo").toString()).contains("Tag não encontrada");
        assertThat(tagsDe(tarefa)).containsExactly(minha.toString());
    }

    @Test
    void deveFalharExclusaoDeTarefaJaExcluidaAntesDoLote() {
        UUID tarefa = criarTarefa("JaExcLote");
        restTemplate.exchange("/tarefas/" + tarefa, HttpMethod.DELETE, autenticado(), Void.class);

        ResponseEntity<Map> response = lote(Map.of("acao", "EXCLUIR", "ids", List.of(tarefa)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(aplicadas(response)).isEmpty();
        assertThat(falhas(response)).hasSize(1);
        assertThat(falhas(response).get(0).get("motivo").toString()).contains("Tarefa não encontrada");
        assertThat(idsExcluidos(response)).isEmpty();
        assertThat(buscar(tarefa).get("deletada")).isEqualTo(true);
    }

    @Test
    void deveFalharRestauracaoDeTarefaJaAtiva() {
        UUID tarefa = criarTarefa("JaAtiva");

        ResponseEntity<Map> response = lote(Map.of("acao", "RESTAURAR", "ids", List.of(tarefa)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(aplicadas(response)).isEmpty();
        assertThat(falhas(response)).hasSize(1);
        assertThat(falhas(response).get(0).get("motivo").toString()).contains("Tarefa não encontrada");
        assertThat(buscar(tarefa).get("deletada")).isEqualTo(false);
    }

    @Test
    void deveFalharAlterarProjetoDeTarefaExcluida() {
        UUID tarefa = criarTarefa("ProjDel");
        restTemplate.exchange("/tarefas/" + tarefa, HttpMethod.DELETE, autenticado(), Void.class);

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ALTERAR_PROJETO",
                "ids", List.of(tarefa),
                "semProjeto", true));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(falhas(response)).hasSize(1);
        assertThat(falhas(response).get(0).get("motivo").toString()).contains("Tarefa não encontrada");
        assertThat(buscar(tarefa).get("deletada")).isEqualTo(true);
    }

    @Test
    void deveRetornar400QuandoIdsContemNulo() {
        UUID tarefa = criarTarefa("IdNulo");
        Map<String, Object> body = new HashMap<>();
        body.put("acao", "EXCLUIR");
        List<Object> ids = new ArrayList<>();
        ids.add(tarefa.toString());
        ids.add(null);
        body.put("ids", ids);

        ResponseEntity<Map> response = lote(body);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(buscar(tarefa).get("deletada")).isEqualTo(false);
    }

    @Test
    void deveRetornar400QuandoTagIdsContemNulo() {
        UUID tarefa = criarTarefa("TagNula");
        Map<String, Object> body = new HashMap<>();
        body.put("acao", "ADICIONAR_TAGS");
        body.put("ids", List.of(tarefa));
        List<Object> tagIds = new ArrayList<>();
        tagIds.add(null);
        body.put("tagIds", tagIds);

        ResponseEntity<Map> response = lote(body);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(tagsDe(tarefa)).isEmpty();
    }

    @Test
    void deveRetornar403QuandoAgenteExcluiEmLote() {
        UUID tarefa = criarTarefa("AgenteExc");

        ResponseEntity<Map> response = loteCom(tokenAgente(), Map.of("acao", "EXCLUIR", "ids", List.of(tarefa)));

        assertThat(response.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(response.getBody().get("title")).isEqualTo("Agente sem permissão");
        assertThat(buscar(tarefa).get("deletada")).isEqualTo(false);
    }

    @Test
    void deveRetornar403QuandoAgenteRestauraEmLote() {
        UUID tarefa = criarTarefa("AgenteRest");
        lote(Map.of("acao", "EXCLUIR", "ids", List.of(tarefa)));

        ResponseEntity<Map> response = loteCom(tokenAgente(), Map.of("acao", "RESTAURAR", "ids", List.of(tarefa)));

        assertThat(response.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(response.getBody().get("title")).isEqualTo("Agente sem permissão");
        assertThat(buscar(tarefa).get("deletada")).isEqualTo(true);
    }

    @Test
    void devePermitirAgenteAlterarPrazoEmLote() {
        UUID tarefa = criarTarefa("AgentePrazo");

        ResponseEntity<Map> response = loteCom(tokenAgente(), Map.of(
                "acao", "ALTERAR_PRAZO",
                "ids", List.of(tarefa),
                "prazo", Instant.now().plus(4, ChronoUnit.DAYS).toString()));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(aplicadas(response)).hasSize(1);
        assertThat(buscar(tarefa).get("prazo")).isNotNull();
    }

    @Test
    void deveRetornar400QuandoTagIdsDoPedidoPassamDe100() {
        UUID tarefa = criarTarefa("TagsDemais");
        List<UUID> tags = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            tags.add(UUID.randomUUID());
        }

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "ADICIONAR_TAGS",
                "ids", List.of(tarefa),
                "tagIds", tags));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(tagsDe(tarefa)).isEmpty();
    }

    @Test
    void deveRetornar400QuandoTagIdsDoFiltroPassamDe100() {
        UUID tarefa = criarTarefa("FiltroTagsDemais");
        List<UUID> tags = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            tags.add(UUID.randomUUID());
        }

        ResponseEntity<Map> response = lote(Map.of(
                "acao", "CONCLUIR",
                "filtro", Map.of("tagIds", tags)));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(buscar(tarefa).get("status")).isNotEqualTo("FINALIZADA");
    }

    @Test
    void deveContarPaiEFilhaAtivaNaPreviaDeExclusao() {
        UUID pai = criarTarefa("PaiPrevia");
        criarFilha(pai, "FilhaPrevia");

        ResponseEntity<Map> response = previa(Map.of("ids", List.of(pai)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("totalAfetadas")).isEqualTo(2);
        assertThat(buscar(pai).get("deletada")).isEqualTo(false);
    }

    @Test
    void deveContarCascataNaPreviaPeloFiltro() {
        UUID pai = criarTarefa("PaiFiltroPrevia");
        criarFilha(pai, "FilhaFiltroPrevia");

        ResponseEntity<Map> response = previa(Map.of("filtro", Map.of("somenteRaizes", true)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(((Number) response.getBody().get("totalAfetadas")).intValue()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void naoDeveContarTarefaDeOutroUsuarioNaPrevia() {
        UUID minha = criarTarefa("MinhaPrevia");
        String outro = tokenDeOutro();
        UUID alheia = criarTarefaCom(outro, "AlheiaPrevia");

        ResponseEntity<Map> response = previa(Map.of("ids", List.of(minha, alheia)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("totalAfetadas")).isEqualTo(1);
        assertThat(buscarCom(outro, alheia).get("deletada")).isEqualTo(false);
    }

    @Test
    void naoDeveContarTarefaJaExcluidaNaPrevia() {
        UUID tarefa = criarTarefa("JaExcPrevia");
        restTemplate.exchange("/tarefas/" + tarefa, HttpMethod.DELETE, autenticado(), Void.class);

        ResponseEntity<Map> response = previa(Map.of("ids", List.of(tarefa)));

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(response.getBody().get("totalAfetadas")).isEqualTo(0);
    }

    @Test
    void deveRetornar400QuandoPreviaNaoTemSelecao() {
        ResponseEntity<Map> response = previa(Map.of());

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody().get("title")).isEqualTo("Lote inválido");
    }

    @Test
    void deveRetornar400QuandoPreviaTemIdsEFiltro() {
        UUID tarefa = criarTarefa("DoisModosPrevia");

        ResponseEntity<Map> response = previa(Map.of(
                "ids", List.of(tarefa),
                "filtro", Map.of("somenteRaizes", true)));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody().get("title")).isEqualTo("Lote inválido");
        assertThat(buscar(tarefa).get("deletada")).isEqualTo(false);
    }

    @Test
    void deveRetornar400QuandoPreviaTemIdNulo() {
        UUID tarefa = criarTarefa("IdNuloPrevia");
        Map<String, Object> body = new HashMap<>();
        List<Object> ids = new ArrayList<>();
        ids.add(tarefa.toString());
        ids.add(null);
        body.put("ids", ids);

        ResponseEntity<Map> response = previa(body);

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(buscar(tarefa).get("deletada")).isEqualTo(false);
    }

    @Test
    void deveRetornar401NaPreviaSemToken() {
        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/tarefas/lote/previa-exclusao", json(Map.of("ids", List.of(UUID.randomUUID()))), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void deveRetornar403QuandoAgentePedePreviaDeExclusao() {
        UUID tarefa = criarTarefa("AgentePrevia");

        ResponseEntity<Map> response = restTemplate.exchange(
                "/tarefas/lote/previa-exclusao",
                HttpMethod.POST,
                autenticadoJsonCom(tokenAgente(), Map.of("ids", List.of(tarefa))),
                Map.class);

        assertThat(response.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(response.getBody().get("title")).isEqualTo("Agente sem permissão");
        assertThat(buscar(tarefa).get("deletada")).isEqualTo(false);
    }

    private ResponseEntity<Map> previa(Map<String, ?> body) {
        return restTemplate.exchange(
                "/tarefas/lote/previa-exclusao", HttpMethod.POST, autenticadoJson(body), Map.class);
    }

    private ResponseEntity<Map> lote(Map<String, ?> body) {
        return loteCom(accessToken, body);
    }

    private ResponseEntity<Map> loteCom(String token, Map<String, ?> body) {
        return restTemplate.exchange("/tarefas/lote", HttpMethod.POST, autenticadoJsonCom(token, body), Map.class);
    }

    private String tokenAgente() {
        ResponseEntity<Map> me = restTemplate.exchange("/me", HttpMethod.GET, autenticado(), Map.class);
        UUID usuarioId = UUID.fromString(me.getBody().get("id").toString());
        return jwtService.emitirAccessToken(usuarioId, OrigemSessao.MCP);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> aplicadas(ResponseEntity<Map> response) {
        return (List<Map<String, Object>>) response.getBody().get("aplicadas");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> falhas(ResponseEntity<Map> response) {
        return (List<Map<String, Object>>) response.getBody().get("falhas");
    }

    @SuppressWarnings("unchecked")
    private static List<String> idsExcluidos(ResponseEntity<Map> response) {
        return ((List<Object>) response.getBody().get("idsExcluidos")).stream().map(Object::toString).toList();
    }

    private Map<String, Object> buscar(UUID id) {
        return buscarCom(accessToken, id);
    }

    private Map<String, Object> buscarCom(String token, UUID id) {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/tarefas/" + id, HttpMethod.GET, autenticadoCom(token), Map.class);
        return response.getBody();
    }

    @SuppressWarnings("unchecked")
    private List<String> tagsDe(UUID id) {
        List<Map<String, Object>> tags = (List<Map<String, Object>>) buscar(id).get("tags");
        return tags.stream().map(t -> t.get("id").toString()).toList();
    }

    private void patchTags(UUID tarefa, List<UUID> tagIds) {
        restTemplate.exchange(
                "/tarefas/" + tarefa,
                HttpMethod.PATCH,
                autenticadoJson(Map.of("tagIds", tagIds)),
                Map.class);
    }

    private UUID criarTarefa(String titulo) {
        return criarTarefaCom(accessToken, titulo);
    }

    private UUID criarTarefaCom(String token, String titulo) {
        Map<String, Object> body = new HashMap<>();
        body.put("titulo", titulo);
        body.put("prazo", Instant.now().plus(2, ChronoUnit.DAYS).toString());
        body.put("duracaoMinutos", 30);
        ResponseEntity<Map> response = restTemplate.exchange(
                "/tarefas", HttpMethod.POST, autenticadoJsonCom(token, body), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private UUID criarFilha(UUID pai, String titulo) {
        Map<String, Object> body = new HashMap<>();
        body.put("titulo", titulo);
        body.put("parentId", pai.toString());
        body.put("duracaoMinutos", 15);
        ResponseEntity<Map> response = restTemplate.exchange(
                "/tarefas", HttpMethod.POST, autenticadoJson(body), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private UUID criarTag(String nome) {
        return criarTagCom(accessToken, nome);
    }

    private UUID criarTagCom(String token, String nome) {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/tags", HttpMethod.POST, autenticadoJsonCom(token, Map.of("nome", nome)), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private UUID criarProjeto(String nome) {
        ResponseEntity<Map> response = restTemplate.exchange(
                "/projetos", HttpMethod.POST, autenticadoJson(Map.of("nome", nome)), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private String tokenDeOutro() {
        String email = "outro-lote-" + UUID.randomUUID() + "@email.com";
        restTemplate.postForEntity(
                "/usuarios", json(Map.of("nome", "Outro", "email", email, "senha", SENHA)), Map.class);
        return restTemplate.postForEntity(
                "/auth/login", json(Map.of("email", email, "senha", SENHA)), Map.class)
                .getBody().get("accessToken").toString();
    }

    private HttpEntity<Void> autenticado() {
        return autenticadoCom(accessToken);
    }

    private HttpEntity<Void> autenticadoCom(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return new HttpEntity<>(headers);
    }

    private HttpEntity<?> autenticadoJson(Object body) {
        return autenticadoJsonCom(accessToken, body);
    }

    private HttpEntity<?> autenticadoJsonCom(String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        return new HttpEntity<>(body, headers);
    }

    private static HttpEntity<Map<String, ?>> json(Map<String, ?> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }
}
