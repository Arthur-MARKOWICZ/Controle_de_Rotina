package com.controlerotina.tarefa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.jwt.JwtService;
import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.integracao.github.service.RepositorioGithubService;
import com.controlerotina.planner.service.PropostaGeracaoService;
import com.controlerotina.tarefa.service.GithubIssueTarefaService;

/** Recorrência de tarefa: regra, geração da sucessora por cada caminho, cancelamento e exclusão. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class TarefaRecorrenciaIT {

    private static final String SENHA = "Senha@123";
    /** Terça, 12:00 BRT. */
    private static final Instant AGORA = Instant.parse("2027-01-12T15:00:00Z");
    private static final String SEXTA = "2027-01-15T21:00:00Z";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        Clock relogio() {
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
    JwtService jwtService;

    @MockitoSpyBean
    PropostaGeracaoService propostaGeracaoService;

    @MockitoBean
    GithubIssueTarefaService issueTarefaService;

    @MockitoBean
    RepositorioGithubService repositorioGithubService;

    private String token;

    @BeforeEach
    void cadastrarELogar() {
        token = tokenDeNovoUsuario();
    }

    // ── Regra ────────────────────────────────────────────────────────────────

    @Test
    void deveCriarTarefaSemanalCopiandoSubtarefasPorPadrao() {
        ResponseEntity<Map> response = enviar(HttpMethod.POST, "/tarefas", corpo("Relatório", SEXTA, "SEMANAL"));

        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        assertThat(response.getBody())
                .containsEntry("recorrencia", "SEMANAL")
                .containsEntry("recorrenciaCopiarSubtarefas", true);
    }

    @Test
    void deveRetornar400QuandoRecorrenciaSemPrazoNaCriacao() {
        ResponseEntity<Map> response = enviar(HttpMethod.POST, "/tarefas",
                Map.of("titulo", "Sem prazo", "recorrencia", "DIARIA"));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Recorrência exige prazo");
        assertThat(contar("titulo = 'Sem prazo'")).isZero();
    }

    @Test
    void deveRetornar400ENaoGravarNadaQuandoRecorrenciaSemPrazoNaAlteracao() {
        UUID id = criar(Map.of("titulo", "Sem prazo"));

        ResponseEntity<Map> response = patch(id, Map.of("recorrencia", "SEMANAL", "titulo", "Mudou"));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Recorrência exige prazo");
        assertThat(buscar(id)).containsEntry("titulo", "Sem prazo").containsEntry("recorrencia", null);
    }

    @Test
    void deveRetornar400QuandoRecorrenciaEmSubtarefa() {
        UUID pai = criar(corpo("Pai", SEXTA, null));
        UUID filho = criarFilho(pai, "Filho");

        ResponseEntity<Map> response = patch(filho, Map.of("recorrencia", "DIARIA", "prazo", SEXTA));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Subtarefa não pode ser recorrente");
        assertThat(buscar(filho)).containsEntry("recorrencia", null);
    }

    @Test
    void naoDeveGerarOcorrenciaDepoisDeRemoverARegraComNulo() {
        UUID id = criar(corpo("Semanal", SEXTA, "SEMANAL"));
        Map<String, Object> remover = new HashMap<>();
        remover.put("recorrencia", null);
        assertThat(patch(id, remover).getStatusCode()).isEqualTo(OK);

        finalizar(id);

        assertThat(sucessoras(id)).isEmpty();
    }

    @Test
    void deveManterARegraQuandoCampoAusente() {
        UUID id = criar(corpo("Semanal", SEXTA, "SEMANAL"));

        assertThat(patch(id, Map.of("titulo", "Novo")).getStatusCode()).isEqualTo(OK);

        assertThat(buscar(id)).containsEntry("recorrencia", "SEMANAL");
    }

    @Test
    void deveRetornar404QuandoDefineRecorrenciaEmTarefaDeOutroUsuario() {
        UUID id = criar(corpo("Minha", SEXTA, null));
        String dono = token;
        token = tokenDeNovoUsuario();

        ResponseEntity<Map> response = patch(id, Map.of("recorrencia", "DIARIA"));

        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        token = dono;
        assertThat(buscar(id)).containsEntry("recorrencia", null);
    }

    // ── Caminhos de conclusão ────────────────────────────────────────────────

    @Test
    void deveCriarSucessoraPendenteAoFinalizarPorStatus() {
        UUID id = criar(corpo("Relatório", SEXTA, "SEMANAL"));

        finalizar(id);

        Map<String, Object> proxima = buscar(sucessora(id));
        assertThat(proxima)
                .containsEntry("status", "PENDENTE")
                .containsEntry("titulo", "Relatório")
                .containsEntry("recorrencia", "SEMANAL")
                .containsEntry("prazo", "2027-01-22T21:00:00Z");
    }

    @Test
    void deveCriarSucessoraAoConcluirPeloTimer() {
        UUID id = criar(corpo("Timer", SEXTA, "SEMANAL"));
        UUID execucao = iniciarHaUmaHora(id);

        ResponseEntity<Map> concluida = enviar(HttpMethod.POST, "/execucoes/" + execucao + "/concluir", null);

        assertThat(concluida.getStatusCode()).isEqualTo(OK);
        assertThat(sucessoras(id)).hasSize(1);
    }

    @Test
    void deveCriarSucessoraAoConcluirDireto() {
        UUID id = criar(corpo("Direto", SEXTA, "DIARIA"));

        assertThat(enviar(HttpMethod.POST, "/tarefas/" + id + "/concluir-direto", Map.of("duracaoMinutos", 30)).getStatusCode())
                .isEqualTo(OK);

        assertThat(sucessoras(id)).hasSize(1);
    }

    @Test
    void deveCriarSucessoraQuandoTodasAsSubtarefasSaoFinalizadasPorStatus() {
        UUID pai = criar(corpo("Pai", SEXTA, "SEMANAL"));
        UUID a = criarFilho(pai, "A");
        UUID b = criarFilho(pai, "B");

        finalizar(a);
        assertThat(sucessoras(pai)).isEmpty();
        finalizar(b);

        assertThat(sucessoras(pai)).hasSize(1);
    }

    @Test
    void deveCriarSucessoraQuandoUltimaSubtarefaEConcluidaPorExecucao() {
        UUID pai = criar(corpo("Pai", SEXTA, "SEMANAL"));
        UUID filho = criarFilho(pai, "Único");

        assertThat(enviar(HttpMethod.POST, "/tarefas/" + filho + "/concluir-direto", Map.of("duracaoMinutos", 60)).getStatusCode())
                .isEqualTo(OK);

        assertThat(sucessoras(pai)).hasSize(1);
    }

    @Test
    void naoDeveCriarSegundaSucessoraAoReabrirEConcluirDeNovo() {
        UUID id = criar(corpo("Repetida", SEXTA, "SEMANAL"));
        finalizar(id);
        assertThat(patch(id, Map.of("status", "PENDENTE")).getStatusCode()).isEqualTo(OK);

        finalizar(id);

        assertThat(sucessoras(id)).hasSize(1);
    }

    @Test
    void naoDeveDuplicarSucessoraEmConclusoesConcorrentes() {
        UUID id = criar(corpo("Corrida", SEXTA, "SEMANAL"));

        CompletableFuture<ResponseEntity<Map>> a =
                CompletableFuture.supplyAsync(() -> patch(id, Map.of("status", "FINALIZADA")));
        CompletableFuture<ResponseEntity<Map>> b =
                CompletableFuture.supplyAsync(() -> patch(id, Map.of("status", "FINALIZADA")));

        assertThat(List.of(a.join().getStatusCode(), b.join().getStatusCode()))
                .contains(OK)
                .allSatisfy(s -> assertThat(s.is5xxServerError()).isFalse());
        assertThat(sucessoras(id)).hasSize(1);
    }

    @Test
    void naoDeveRecriarQuandoSucessoraFoiExcluida() {
        UUID id = criar(corpo("Excluída", SEXTA, "SEMANAL"));
        finalizar(id);
        assertThat(excluir(sucessora(id)).getStatusCode()).isEqualTo(NO_CONTENT);
        patch(id, Map.of("status", "PENDENTE"));

        finalizar(id);

        assertThat(sucessoras(id)).hasSize(1);
        assertThat(contar("titulo = 'Excluída'")).isEqualTo(2);
    }

    @Test
    void naoDeveCriarOcorrenciaQuandoConclusaoERecusadaPorEspera() {
        UUID alvo = criar(Map.of("titulo", "Alvo"));
        UUID id = criar(corpo("Bloqueada", SEXTA, "SEMANAL"));
        assertThat(enviar(HttpMethod.POST, "/tarefas/" + id + "/esperas",
                Map.of("alvoTipo", "TAREFA", "alvoId", alvo.toString())).getStatusCode()).isEqualTo(CREATED);

        ResponseEntity<Map> response = patch(id, Map.of("status", "FINALIZADA"));

        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(response.getBody()).containsEntry("title", "Tarefa bloqueada");
        assertThat(sucessoras(id)).isEmpty();
    }

    // ── Prazo ────────────────────────────────────────────────────────────────

    @Test
    void devePularDatasPassadasNaConclusaoAtrasada() {
        UUID id = criar(corpo("Atrasada", SEXTA, "SEMANAL"));
        jdbc.update("update tarefa set prazo = ? where id = ?",
                Timestamp.from(Instant.parse("2027-01-08T21:00:00Z")), id);

        finalizar(id);

        assertThat(buscar(sucessora(id))).containsEntry("prazo", "2027-01-15T21:00:00Z");
    }

    @Test
    void devePreservarDia31AoAtravessarFevereiro() {
        UUID janeiro = criar(corpo("Mensal", "2027-01-31T15:00:00Z", "MENSAL"));
        finalizar(janeiro);
        UUID fevereiro = sucessora(janeiro);
        assertThat(buscar(fevereiro)).containsEntry("prazo", "2027-02-28T15:00:00Z");

        finalizar(fevereiro);

        assertThat(buscar(sucessora(fevereiro))).containsEntry("prazo", "2027-03-31T15:00:00Z");
    }

    @Test
    void deveRedefinirDiaAncoraQuandoUsuarioMudaOPrazo() {
        UUID id = criar(corpo("Mensal", "2027-01-31T15:00:00Z", "MENSAL"));
        assertThat(patch(id, Map.of("prazo", "2027-02-10T15:00:00Z")).getStatusCode()).isEqualTo(OK);

        finalizar(id);

        assertThat(buscar(sucessora(id))).containsEntry("prazo", "2027-03-10T15:00:00Z");
    }

    // ── Conteúdo ─────────────────────────────────────────────────────────────

    @Test
    void deveCopiarConteudoETagsSemCopiarXpNemExecucoes() {
        UUID tag = idCriado("/tags", Map.of("nome", "rec"));
        UUID projeto = idCriado("/projetos", Map.of("nome", "Projeto"));
        Map<String, Object> body = corpo("Completa", SEXTA, "SEMANAL");
        body.put("descricao", "detalhes");
        body.put("prioridade", "ALTA");
        body.put("duracaoMinutos", 90);
        body.put("projetoId", projeto.toString());
        body.put("tagIds", List.of(tag.toString()));
        UUID id = criar(body);
        finalizar(id);

        UUID proxima = sucessora(id);

        assertThat(buscar(proxima))
                .containsEntry("descricao", "detalhes")
                .containsEntry("prioridade", "ALTA")
                .containsEntry("duracaoMinutos", 90)
                .containsEntry("projetoId", projeto.toString())
                .containsEntry("githubRepo", null);
        assertThat(jdbc.queryForList("select tag_id from tarefa_tag where tarefa_id = ?", UUID.class, proxima))
                .containsExactly(tag);
        assertThat(jdbc.queryForObject(
                "select count(*) from bloco_plano b join execucao e on e.bloco_plano_id = b.id where b.tarefa_id = ?",
                Integer.class, proxima)).isZero();
    }

    @Test
    void deveRecriarSubtarefasPendentesSemPrazoNaMesmaOrdem() {
        UUID pai = criar(corpo("Pai", SEXTA, "SEMANAL"));
        criarFilho(pai, "Primeira");
        UUID excluida = criarFilho(pai, "Excluída");
        criarFilho(pai, "Segunda");
        excluir(excluida);
        finalizar(pai);

        UUID proxima = sucessora(pai);

        assertThat(jdbc.queryForList("select titulo from tarefa where parent_id = ? order by ordem",
                String.class, proxima)).containsExactly("Primeira", "Segunda");
        assertThat(jdbc.queryForObject(
                "select count(*) from tarefa where parent_id = ? and status = 'PENDENTE' and prazo is null",
                Integer.class, proxima)).isEqualTo(2);
        assertThat(buscar(proxima)).containsEntry("duracaoMinutos", 120);
    }

    @Test
    void naoDeveCopiarSubtarefasQuandoOpcaoDesligada() {
        Map<String, Object> body = corpo("Pai", SEXTA, "SEMANAL");
        body.put("recorrenciaCopiarSubtarefas", false);
        UUID pai = criar(body);
        criarFilho(pai, "Filho");
        finalizar(pai);

        UUID proxima = sucessora(pai);

        assertThat(contar("parent_id = '" + proxima + "'")).isZero();
        assertThat(buscar(proxima)).containsEntry("recorrenciaCopiarSubtarefas", false);
    }

    @Test
    void deveCriarSucessoraSemProjetoQuandoProjetoFoiArquivado() {
        UUID projeto = idCriado("/projetos", Map.of("nome", "Vai arquivar"));
        Map<String, Object> body = corpo("No projeto", SEXTA, "SEMANAL");
        body.put("projetoId", projeto.toString());
        UUID id = criar(body);
        assertThat(enviar(HttpMethod.POST, "/projetos/" + projeto + "/arquivar", null).getStatusCode())
                .isEqualTo(OK);

        finalizar(id);

        assertThat(buscar(sucessora(id))).containsEntry("projetoId", null);
    }

    // ── Efeitos de tarefa criada ─────────────────────────────────────────────

    @Test
    void naoDeveCopiarObjetivosNemEsperas() {
        UUID objetivo = idCriado("/objetivos", Map.of("titulo", "Meta"));
        UUID alvo = criar(Map.of("titulo", "Alvo"));
        Map<String, Object> body = corpo("Com vínculos", SEXTA, "SEMANAL");
        body.put("objetivoIds", List.of(objetivo.toString()));
        UUID id = criar(body);
        assertThat(enviar(HttpMethod.POST, "/tarefas/" + id + "/esperas",
                Map.of("alvoTipo", "TAREFA", "alvoId", alvo.toString())).getStatusCode()).isEqualTo(CREATED);
        finalizar(alvo);

        finalizar(id);

        assertThat(buscar(sucessora(id)))
                .containsEntry("objetivos", List.of())
                .containsEntry("esperas", List.of());
    }

    @Test
    void deveColocarASucessoraNoPlanejamento() {
        UUID id = criar(corpo("Planejada", SEXTA, "SEMANAL"));
        clearInvocations(propostaGeracaoService);

        finalizar(id);

        verify(propostaGeracaoService)
                .gerarSeTarefaNaJanelaAprovada(usuarioId(), Instant.parse("2027-01-22T21:00:00Z"));
    }

    @Test
    void deveCriarIssueAutomaticaParaASucessora() {
        UUID projeto = idCriado("/projetos", Map.of("nome", "Com issue"));
        Map<String, Object> body = corpo("Com issue", SEXTA, "SEMANAL");
        body.put("projetoId", projeto.toString());
        UUID id = criar(body);
        jdbc.update("""
                update projeto set github_repo_id = 1, github_repo = 'dono/app', github_criar_issue_auto = true
                 where id = ?
                """, projeto);

        finalizar(id);

        verify(issueTarefaService, timeout(5000)).criar(usuarioId(), sucessora(id), null);
    }

    // ── Cancelamento e exclusão ──────────────────────────────────────────────

    @Test
    void deveEncerrarRepeticaoAoCancelarSemPedirProxima() {
        UUID id = criar(corpo("Encerrar", SEXTA, "SEMANAL"));

        assertThat(patch(id, Map.of("status", "CANCELADA")).getStatusCode()).isEqualTo(OK);

        assertThat(sucessoras(id)).isEmpty();
    }

    @Test
    void devePularParaAProximaSemXpENaoDuplicarAoRepetirOPedido() {
        UUID id = criar(corpo("Pular", SEXTA, "SEMANAL"));
        Map<String, Object> pular = Map.of("status", "CANCELADA", "proximaOcorrencia", true);

        assertThat(patch(id, pular).getStatusCode()).isEqualTo(OK);
        patch(id, pular);

        assertThat(buscar(id)).containsEntry("status", "CANCELADA");
        assertThat(sucessoras(id)).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from xp_evento where origem_id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void deveRetornar400QuandoPedeProximaSemCancelar() {
        UUID id = criar(corpo("Sem cancelar", SEXTA, "SEMANAL"));

        ResponseEntity<Map> response = patch(id, Map.of("proximaOcorrencia", true, "titulo", "Mudou"));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Próxima ocorrência inválida");
        assertThat(buscar(id)).containsEntry("titulo", "Sem cancelar").containsEntry("status", "PENDENTE");
        assertThat(sucessoras(id)).isEmpty();
    }

    @Test
    void deveRetornar400QuandoPedeProximaEmTarefaSemRecorrencia() {
        UUID id = criar(corpo("Comum", SEXTA, null));

        ResponseEntity<Map> response = patch(id, Map.of("status", "CANCELADA", "proximaOcorrencia", true));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Próxima ocorrência inválida");
        assertThat(buscar(id)).containsEntry("status", "PENDENTE");
    }

    @Test
    void naoDeveCriarOcorrenciaAoExcluir() {
        UUID id = criar(corpo("Excluir", SEXTA, "SEMANAL"));

        assertThat(excluir(id).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(sucessoras(id)).isEmpty();
    }

    @Test
    void deveRemoverARegraAoCancelarMesmoReenviandoAERecorrenciaENaoRetomarAoReabrir() {
        UUID id = criar(corpo("Encerrada", SEXTA, "SEMANAL"));

        assertThat(patch(id, Map.of("status", "CANCELADA", "recorrencia", "SEMANAL")).getStatusCode()).isEqualTo(OK);

        assertThat(buscar(id)).containsEntry("recorrencia", null).containsEntry("recorrenciaCopiarSubtarefas", false);
        assertThat(patch(id, Map.of("status", "PENDENTE")).getStatusCode()).isEqualTo(OK);
        finalizar(id);
        assertThat(sucessoras(id)).isEmpty();
    }

    @Test
    void naoDeveRetomarASerieAoConcluirExecucaoAbertaDeTarefaCancelada() {
        UUID id = criar(corpo("Timer cancelado", SEXTA, "SEMANAL"));
        UUID execucao = iniciarHaUmaHora(id);
        assertThat(patch(id, Map.of("status", "CANCELADA")).getStatusCode()).isEqualTo(OK);

        assertThat(enviar(HttpMethod.POST, "/execucoes/" + execucao + "/concluir", null).getStatusCode())
                .isEqualTo(OK);

        assertThat(sucessoras(id)).isEmpty();
    }

    @Test
    void deveUsarAsTagsNovasNaCopiaQuandoOMesmoPatchFinalizaAUltimaSubtarefa() {
        UUID antiga = idCriado("/tags", Map.of("nome", "antiga"));
        UUID nova = idCriado("/tags", Map.of("nome", "nova"));
        UUID pai = criar(corpo("Pai", SEXTA, "SEMANAL"));
        UUID filho = criarFilho(pai, "Filho");
        assertThat(patch(filho, Map.of("tagIds", List.of(antiga.toString()))).getStatusCode()).isEqualTo(OK);

        assertThat(patch(filho, Map.of("status", "FINALIZADA", "tagIds", List.of(nova.toString()))).getStatusCode())
                .isEqualTo(OK);

        assertThat(jdbc.queryForList(
                "select tt.tag_id from tarefa_tag tt join tarefa t on t.id = tt.tarefa_id where t.parent_id = ?",
                UUID.class, sucessora(pai)))
                .containsExactly(nova);
    }

    @Test
    void deveRetornar400QuandoRecorrenciaDesconhecida() {
        UUID id = criar(corpo("Anual", SEXTA, null));

        ResponseEntity<Map> response = patch(id, Map.of("recorrencia", "ANUAL", "titulo", "Mudou"));

        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("title", "Requisição inválida");
        assertThat(buscar(id)).containsEntry("titulo", "Anual").containsEntry("recorrencia", null);
    }

    // ── Agente MCP ───────────────────────────────────────────────────────────

    @Test
    void naoDeveCriarIssueQuandoAgenteConcluiPorStatusComSubtarefas() {
        UUID id = criarComoAgenteEmProjetoComIssueAutomatica();
        UUID filho = criarFilho(id, "Passo");

        finalizar(filho);

        assertThat(sucessoras(id)).hasSize(1);
        verify(issueTarefaService, after(1500).never()).criar(any(), any(), any());
    }

    @Test
    void naoDeveCriarIssueQuandoAgenteConcluiExecucao() {
        UUID id = criarComoAgenteEmProjetoComIssueAutomatica();
        String agente = token;
        token = tokenWeb;
        UUID execucao = iniciarHaUmaHora(id);
        token = agente;

        assertThat(enviar(HttpMethod.POST, "/execucoes/" + execucao + "/concluir", null).getStatusCode())
                .isEqualTo(OK);

        assertThat(sucessoras(id)).hasSize(1);
        verify(issueTarefaService, after(1500).never()).criar(any(), any(), any());
    }

    // ── LGPD ─────────────────────────────────────────────────────────────────

    @Test
    @SuppressWarnings("unchecked")
    void deveExportarOsCamposDeRecorrencia() {
        criar(corpo("Exportada", SEXTA, "MENSAL"));

        ResponseEntity<Map> response = enviar(HttpMethod.GET, "/me/export", null);

        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat((List<Map<String, Object>>) response.getBody().get("tarefas"))
                .singleElement()
                .satisfies(t -> assertThat(t)
                        .containsEntry("recorrencia", "MENSAL")
                        .containsEntry("recorrenciaCopiarSubtarefas", true));
    }

    // ── Apoio ────────────────────────────────────────────────────────────────

    private String tokenWeb;

    /** Deixa {@code token} como sessão de agente MCP e a tarefa semanal num projeto com issue automática. */
    private UUID criarComoAgenteEmProjetoComIssueAutomatica() {
        UUID projeto = idCriado("/projetos", Map.of("nome", "Com issue"));
        jdbc.update("""
                update projeto set github_repo_id = 1, github_repo = 'dono/app', github_criar_issue_auto = true
                 where id = ?
                """, projeto);
        tokenWeb = token;
        token = jwtService.emitirAccessToken(usuarioId(), OrigemSessao.MCP);
        Map<String, Object> body = corpo("Agente", SEXTA, "SEMANAL");
        body.put("projetoId", projeto.toString());
        return criar(body);
    }

    private UUID iniciarHaUmaHora(UUID tarefa) {
        ResponseEntity<Map> iniciada =
                enviar(HttpMethod.POST, "/tarefas/" + tarefa + "/iniciar", Map.of("duracaoMinutos", 30));
        assertThat(iniciada.getStatusCode().is2xxSuccessful()).isTrue();
        UUID execucao = UUID.fromString(iniciada.getBody().get("id").toString());
        jdbc.update("update execucao set iniciado_em = ? where id = ?",
                Timestamp.from(AGORA.minusSeconds(3600)), execucao);
        return execucao;
    }

    private static Map<String, Object> corpo(String titulo, String prazo, String recorrencia) {
        Map<String, Object> body = new HashMap<>();
        body.put("titulo", titulo);
        body.put("prazo", OffsetDateTime.parse(prazo).toInstant().toString());
        if (recorrencia != null) {
            body.put("recorrencia", recorrencia);
        }
        return body;
    }

    private UUID criar(Map<String, Object> body) {
        return idCriado("/tarefas", body);
    }

    private UUID criarFilho(UUID pai, String titulo) {
        return criar(Map.of("titulo", titulo, "parentId", pai.toString(), "duracaoMinutos", 60));
    }

    private UUID idCriado(String path, Map<String, Object> body) {
        ResponseEntity<Map> response = enviar(HttpMethod.POST, path, body);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private void finalizar(UUID id) {
        assertThat(patch(id, Map.of("status", "FINALIZADA")).getStatusCode()).isEqualTo(OK);
    }

    private ResponseEntity<Map> patch(UUID id, Map<String, Object> body) {
        return enviar(HttpMethod.PATCH, "/tarefas/" + id, body);
    }

    private ResponseEntity<Map> excluir(UUID id) {
        return enviar(HttpMethod.DELETE, "/tarefas/" + id, null);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> buscar(UUID id) {
        ResponseEntity<Map> response = enviar(HttpMethod.GET, "/tarefas/" + id, null);
        assertThat(response.getStatusCode()).isEqualTo(OK);
        return response.getBody();
    }

    private List<UUID> sucessoras(UUID origem) {
        return jdbc.queryForList("select id from tarefa where recorrencia_anterior_id = ?", UUID.class, origem);
    }

    private UUID sucessora(UUID origem) {
        List<UUID> ids = sucessoras(origem);
        assertThat(ids).hasSize(1);
        return ids.get(0);
    }

    private UUID usuarioId() {
        return UUID.fromString(enviar(HttpMethod.GET, "/me", null).getBody().get("id").toString());
    }

    private int contar(String condicao) {
        return jdbc.queryForObject(
                "select count(*) from tarefa where usuario_id = ? and " + condicao, Integer.class, usuarioId());
    }

    private ResponseEntity<Map> enviar(HttpMethod metodo, String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        if (body != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        return restTemplate.exchange(path, metodo, new HttpEntity<>(body, headers), Map.class);
    }

    private String tokenDeNovoUsuario() {
        String email = "recorrencia-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity(
                "/usuarios", Map.of("nome", "Recorrente", "email", email, "senha", SENHA), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity(
                "/auth/login", Map.of("email", email, "senha", SENHA), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        return login.getBody().get("accessToken").toString();
    }
}
