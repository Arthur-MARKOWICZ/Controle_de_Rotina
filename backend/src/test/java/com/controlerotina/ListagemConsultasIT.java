package com.controlerotina;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.execucao.entity.Execucao;
import com.controlerotina.execucao.entity.StatusExecucao;
import com.controlerotina.execucao.repository.ExecucaoRepository;
import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.planner.entity.BlocoPlano;
import com.controlerotina.planner.entity.Plano;
import com.controlerotina.planner.entity.StatusPlano;
import com.controlerotina.planner.repository.BlocoPlanoRepository;
import com.controlerotina.planner.repository.PlanoRepository;

import jakarta.persistence.EntityManagerFactory;

/**
 * O número de consultas das listagens não pode crescer com o número de itens (issue #235).
 * Nomes dos vínculos derivam do título do item ("tag:", "obj:", "proj:", "alvo:"), então vínculo trocado falha.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true",
        // O application.yml de teste sobrepõe o principal; mantém o mesmo valor de produção.
        "spring.jpa.open-in-view=false"
})
@AutoConfigureTestRestTemplate
@Testcontainers
class ListagemConsultasIT {

    private static final String SENHA = "Senha@123";
    /** Amanhã: prazo nunca cai no passado, qualquer que seja a hora da execução. */
    private static final LocalDate DIA = LocalDate.now(PeriodoBRT.ZONE).plusDays(1);
    private static final int POUCOS = 2;
    private static final int MUITOS = 10;

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    @Autowired
    PlanoRepository planoRepository;

    @Autowired
    BlocoPlanoRepository blocoPlanoRepository;

    @Autowired
    ExecucaoRepository execucaoRepository;

    private Usuario dono;

    enum Listagem {
        TAREFAS("/tarefas?size=100"),
        HABITOS("/habitos?size=100"),
        HABITOS_DO_DIA("/habitos/do-dia?data=" + DIA),
        PANORAMA("/habitos/panorama"),
        PROJETOS("/projetos?size=100"),
        OBJETIVOS("/objetivos?size=100"),
        DECIDIR("/decidir?size=100"),
        EXECUCOES("/execucoes?data=" + DIA),
        PLANO("/planos?data=" + DIA),
        CALENDARIO("/calendario?dataDe=" + DIA + "&dataAte=" + DIA),
        MARCOS("/historico/marcos"),
        SEMANAS_CUMPRIDAS("/historico/semanas-cumpridas");

        final String url;

        Listagem(String url) {
            this.url = url;
        }
    }

    private static final class Usuario {
        final String token;
        final UUID id;
        final String prefixo;
        UUID planoId;
        int blocos;

        Usuario(String token, UUID id, String prefixo) {
            this.token = token;
            this.id = id;
            this.prefixo = prefixo;
        }
    }

    private record Medida(long consultas, Object corpo) {
    }

    @BeforeEach
    void cadastrarDono() {
        dono = cadastrar("");
    }

    @ParameterizedTest
    @EnumSource(Listagem.class)
    void deveManterNumeroDeConsultasQuandoItensPassamDeDoisParaDez(Listagem listagem) {
        semear(listagem, dono, 0, POUCOS);
        Medida poucos = medir(listagem, dono);
        conferir(listagem, dono, poucos.corpo(), POUCOS);

        semear(listagem, dono, POUCOS, MUITOS);
        Medida muitos = medir(listagem, dono);

        conferir(listagem, dono, muitos.corpo(), MUITOS);
        assertThat(muitos.consultas()).as("consultas de %s", listagem.url).isEqualTo(poucos.consultas());
    }

    @ParameterizedTest
    @EnumSource(Listagem.class)
    void naoDeveMudarConsultasNemConteudoQuandoOutroUsuarioTemMuitosItens(Listagem listagem) {
        semear(listagem, dono, 0, POUCOS);
        Medida antes = medir(listagem, dono);

        semear(listagem, cadastrar("Alheio "), 0, MUITOS);
        Medida depois = medir(listagem, dono);

        conferir(listagem, dono, depois.corpo(), POUCOS);
        assertThat(depois.corpo().toString()).doesNotContain("Alheio ");
        assertThat(depois.consultas()).isEqualTo(antes.consultas());
    }

    @ParameterizedTest
    @EnumSource(value = Listagem.class, names = {"TAREFAS", "HABITOS", "HABITOS_DO_DIA", "PANORAMA"})
    void naoDeveListarNemContarConsultasDeItensExcluidos(Listagem listagem) {
        semear(listagem, dono, 0, POUCOS);
        Medida antes = medir(listagem, dono);

        for (String recurso : semear(listagem, dono, POUCOS, MUITOS)) {
            assertThat(chamar(HttpMethod.DELETE, recurso, dono, null).getStatusCode()).isEqualTo(NO_CONTENT);
        }
        Medida depois = medir(listagem, dono);

        conferir(listagem, dono, depois.corpo(), POUCOS);
        assertThat(depois.consultas()).isEqualTo(antes.consultas());
    }

    @ParameterizedTest
    @EnumSource(Listagem.class)
    void deveResponderListaVaziaSemConsultarVinculosPorItem(Listagem listagem) {
        if (listagem == Listagem.PLANO) {
            planoDe(dono); // sem plano a rota é 404; aqui a lista vazia é um plano sem blocos
        }
        Medida vazia = medir(listagem, dono);
        conferir(listagem, dono, vazia.corpo(), 0);

        semear(listagem, dono, 0, POUCOS);
        Medida comItens = medir(listagem, dono);

        assertThat(vazia.consultas()).isLessThanOrEqualTo(comItens.consultas());
    }

    @ParameterizedTest
    @EnumSource(Listagem.class)
    void deveRetornar401SemToken(Listagem listagem) {
        ResponseEntity<Map> response = restTemplate.getForEntity(listagem.url, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(response.getBody().get("title")).isEqualTo("Não autorizado");
    }

    @ParameterizedTest
    @EnumSource(Listagem.class)
    void deveRetornar401ComTokenInvalido(Listagem listagem) {
        ResponseEntity<Map> response = restTemplate.exchange(
                listagem.url, HttpMethod.GET, comToken("token-invalido", null), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(response.getBody().get("title")).isEqualTo("Não autorizado");
    }

    @Test
    void devePreservarOrdemEPaginacaoDosHabitosComSeusDiasELembretes() {
        semear(Listagem.HABITOS, dono, 0, MUITOS);

        Map<?, ?> pagina = (Map<?, ?>) chamar(HttpMethod.GET, "/habitos?page=1&size=4", dono, null).getBody();

        assertThat(lista(pagina.get("content")))
                .extracting(h -> h.get("titulo"))
                .containsExactly("Habito 4", "Habito 5", "Habito 6", "Habito 7");
        lista(pagina.get("content")).forEach(h -> conferirHabito(dono, h));
        assertThat(((Map<?, ?>) pagina.get("page")).get("totalElements")).isEqualTo(MUITOS);
    }

    // ---------- medição ----------

    private Medida medir(Listagem listagem, Usuario usuario) {
        // Aquecimento: cache do filtro JWT e escritas preguiçosas na leitura.
        assertThat(chamar(HttpMethod.GET, listagem.url, usuario, null).getStatusCode()).isEqualTo(OK);
        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        estatisticas.clear();

        ResponseEntity<Object> response = chamar(HttpMethod.GET, listagem.url, usuario, null);

        long consultas = estatisticas.getPrepareStatementCount();
        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(consultas).as("estatísticas do Hibernate ligadas").isPositive();
        return new Medida(consultas, response.getBody());
    }

    // ---------- massa ----------

    /** Cria os itens [de, ate) da listagem e devolve as URLs para excluí-los (só tarefas e hábitos). */
    private List<String> semear(Listagem listagem, Usuario u, int de, int ate) {
        List<String> criados = new ArrayList<>();
        for (int i = de; i < ate; i++) {
            switch (listagem) {
                case TAREFAS -> criados.addAll(semearTarefaComFilha(u, i));
                case HABITOS, HABITOS_DO_DIA, PANORAMA -> criados.add("/habitos/" + criarHabito(u, i));
                case PROJETOS -> semearProjeto(u, i);
                case OBJETIVOS -> semearObjetivo(u, i);
                case DECIDIR -> semearDecidir(u, i);
                case EXECUCOES, PLANO -> {
                    criarBlocoDeTarefa(u, i);
                    criarBlocoDeHabito(u, i);
                }
                case CALENDARIO -> {
                    UUID tarefaId = criarBlocoDeTarefa(u, i);
                    jdbcTemplate.update("update tarefa set prazo = ? where id = ?",
                            OffsetDateTime.ofInstant(
                                    DIA.atTime(12, 0).atZone(PeriodoBRT.ZONE).toInstant(), ZoneOffset.UTC),
                            tarefaId);
                    criarBlocoDeHabito(u, i);
                }
                case MARCOS -> semearMarco(u, i);
                case SEMANAS_CUMPRIDAS -> semearSemanaCumprida(u, i);
            }
        }
        return criados;
    }

    private void semearMarco(Usuario u, int i) {
        jdbcTemplate.update("""
                insert into marco (id, usuario_id, tipo, objetivo_id, limite, alcancado_em, created_at)
                values (?, ?, 'HORAS_OBJETIVO', ?, 10, ?, now())
                """, UUID.randomUUID(), u.id, criarObjetivo(u, u.prefixo + "Objetivo " + i), DIA.minusDays(i + 1));
    }

    /** Uma semana encerrada (a i-ésima para trás) com 3 dias de plano aprovado, todos concluídos. */
    private void semearSemanaCumprida(Usuario u, int i) {
        LocalDate segunda = PeriodoBRT.segundaDaSemana(DIA.minusDays(1)).minusWeeks(i + 1);
        UUID tarefa = criar(u, "/tarefas", Map.of("titulo", u.prefixo + "Tarefa " + i, "duracaoMinutos", 90));
        Instant agora = Instant.now();
        for (int dia = 0; dia < 3; dia++) {
            UUID plano = planoRepository.save(new Plano(UUID.randomUUID(), u.id, segunda.plusDays(dia), 1,
                    StatusPlano.APROVADO, false, null, null, agora, agora, agora)).getId();
            concluir(u, blocoPlanoRepository.save(
                    new BlocoPlano(UUID.randomUUID(), plano, tarefa, 30, 1, agora, agora)));
        }
    }

    /** Pai (projeto, tag, objetivo, espera) + filha (tag): cobre título do pai, filhos, restante e bloqueio. */
    private List<String> semearTarefaComFilha(Usuario u, int i) {
        String titulo = u.prefixo + "Tarefa " + i;
        String filha = u.prefixo + "Filha " + i;
        UUID pai = criarTarefaComEspera(u, titulo, List.of(criarObjetivo(u, "obj:" + titulo)));
        UUID filhaId = criar(u, "/tarefas", Map.of(
                "titulo", filha, "duracaoMinutos", 30, "parentId", pai,
                "tagIds", List.of(criarTag(u, "tag:" + filha))));
        return List.of("/tarefas/" + filhaId, "/tarefas/" + pai);
    }

    private UUID criarTarefaComEspera(Usuario u, String titulo, List<UUID> objetivos) {
        UUID tarefa = criar(u, "/tarefas", Map.of(
                "titulo", titulo,
                "duracaoMinutos", 30,
                "projetoId", criar(u, "/projetos", Map.of("nome", "proj:" + titulo)),
                "tagIds", List.of(criarTag(u, "tag:" + titulo)),
                "objetivoIds", objetivos));
        UUID alvo = criar(u, "/projetos", Map.of("nome", "alvo:" + titulo));
        criar(u, "/tarefas/" + tarefa + "/esperas", Map.of("alvoTipo", "PROJETO", "alvoId", alvo));
        return tarefa;
    }

    private void semearProjeto(Usuario u, int i) {
        String nome = u.prefixo + "Projeto " + i;
        UUID projeto = criar(u, "/projetos", Map.of(
                "nome", nome,
                "tagIds", List.of(criarTag(u, "tag:" + nome)),
                "objetivoIds", List.of(criarObjetivo(u, "obj:" + nome))));
        UUID alvo = criar(u, "/tarefas", Map.of("titulo", "alvo:" + nome, "duracaoMinutos", 30));
        criar(u, "/projetos/" + projeto + "/esperas", Map.of("alvoTipo", "TAREFA", "alvoId", alvo));
    }

    private void semearObjetivo(Usuario u, int i) {
        String titulo = u.prefixo + "Objetivo " + i;
        List<UUID> objetivo = List.of(criarObjetivo(u, titulo));
        // Metade das metas lança à mão e metade soma de um hábito de métrica.
        if (i % 2 == 0) {
            assertThat(chamar(HttpMethod.PATCH, "/objetivos/" + objetivo.get(0), u,
                    Map.of("alvo", Map.of("valor", 12, "unidade", "livros"))).getStatusCode()).isEqualTo(OK);
            assertThat(chamar(HttpMethod.POST, "/objetivos/" + objetivo.get(0) + "/lancamentos", u,
                    Map.of("id", UUID.randomUUID(), "data", LocalDate.now(PeriodoBRT.ZONE).toString(), "valor", 2))
                    .getStatusCode()).isEqualTo(CREATED);
        } else {
            UUID fonte = criar(u, "/habitos", Map.of("titulo", "m:" + titulo, "tipo", "METRICA",
                    "unidade", "km", "metaDiaria", 5, "diasSemana", List.of(DiaSemana.values())));
            assertThat(chamar(HttpMethod.PATCH, "/objetivos/" + objetivo.get(0), u,
                    Map.of("alvo", Map.of("valor", 12, "habitoId", fonte))).getStatusCode()).isEqualTo(OK);
            assertThat(chamar(HttpMethod.PUT, "/habitos/" + fonte + "/metrica/dia", u, Map.of("valor", 2))
                    .getStatusCode()).isEqualTo(OK);
        }
        criar(u, "/tarefas", Map.of("titulo", "t:" + titulo, "duracaoMinutos", 30, "objetivoIds", objetivo));
        UUID projeto = criar(u, "/projetos", Map.of("nome", "proj:" + titulo, "objetivoIds", objetivo));
        criar(u, "/tarefas", Map.of("titulo", "tp:" + titulo, "duracaoMinutos", 30, "projetoId", projeto));
        criar(u, "/habitos", Map.of("titulo", "h:" + titulo, "duracaoMinutos", 30,
                "diasSemana", List.of(DiaSemana.de(DIA)), "objetivoIds", objetivo));
    }

    private void semearDecidir(Usuario u, int i) {
        String titulo = u.prefixo + "Decidir " + i;
        criar(u, "/decidir", Map.of(
                "titulo", titulo,
                "projetoId", criar(u, "/projetos", Map.of("nome", "proj:" + titulo)),
                "tagIds", List.of(criarTag(u, "tag:" + titulo))));
    }

    /** Índices ímpares são hábitos de métrica, para os dois caminhos de leitura existirem desde os 2 itens. */
    private UUID criarHabito(Usuario u, int i) {
        String titulo = u.prefixo + "Habito " + i;
        Map<String, Object> corpo = new java.util.HashMap<>(Map.of(
                "titulo", titulo,
                "diasSemana", dias(i),
                "horarioPreferencial", LocalTime.of(7, i).toString(),
                "lembretesMinutosAntes", lembretes(i),
                "tagIds", List.of(criarTag(u, "tag:" + titulo)),
                "objetivoIds", List.of(criarObjetivo(u, "obj:" + titulo))));
        if (i % 2 == 0) {
            corpo.put("duracaoMinutos", 30);
        } else {
            corpo.put("tipo", "METRICA");
            corpo.put("unidade", "copos");
            corpo.put("metaDiaria", 8);
        }
        return criar(u, "/habitos", corpo);
    }

    private UUID criarBlocoDeTarefa(Usuario u, int i) {
        UUID tarefa = criarTarefaComEspera(u, u.prefixo + "Tarefa " + i, List.of());
        UUID plano = planoDe(u);
        Instant agora = Instant.now();
        BlocoPlano bloco = blocoPlanoRepository.save(
                new BlocoPlano(UUID.randomUUID(), plano, tarefa, 30, ++u.blocos, agora, agora));
        concluir(u, bloco);
        return tarefa;
    }

    private void criarBlocoDeHabito(Usuario u, int i) {
        // Índice par: hábito de tempo, que é o único que vai para o plano.
        UUID habito = criarHabito(u, i * 2);
        UUID plano = planoDe(u);
        Instant agora = Instant.now();
        BlocoPlano bloco = blocoPlanoRepository.save(
                new BlocoPlano(UUID.randomUUID(), plano, null, habito, 30, ++u.blocos, agora, agora));
        concluir(u, bloco);
    }

    private void concluir(Usuario u, BlocoPlano bloco) {
        Instant agora = Instant.now();
        execucaoRepository.save(new Execucao(UUID.randomUUID(), u.id, bloco.getId(), StatusExecucao.CONCLUIDO,
                agora.minusSeconds(1800), agora, null, agora, agora));
    }

    /** Gravado direto: gerar/aprovar pela API escolheria os blocos sozinho. */
    private UUID planoDe(Usuario u) {
        if (u.planoId == null) {
            Instant agora = Instant.now();
            u.planoId = planoRepository.save(new Plano(UUID.randomUUID(), u.id, DIA, 1, StatusPlano.APROVADO,
                    false, null, null, agora, agora, agora)).getId();
        }
        return u.planoId;
    }

    private static Set<DiaSemana> dias(int i) {
        Set<DiaSemana> dias = EnumSet.of(DiaSemana.de(DIA));
        List<DiaSemana> outros = Arrays.stream(DiaSemana.values()).filter(d -> d != DiaSemana.de(DIA)).toList();
        IntStream.range(0, outros.size()).filter(b -> (i >> b & 1) == 1).forEach(b -> dias.add(outros.get(b)));
        return dias;
    }

    private static List<Integer> lembretes(int i) {
        int[] opcoes = {0, 5, 10};
        return IntStream.range(0, opcoes.length).filter(b -> (i >> b & 1) == 1).mapToObj(b -> opcoes[b]).toList();
    }

    // ---------- conferência ----------

    private void conferir(Listagem listagem, Usuario u, Object corpo, int n) {
        switch (listagem) {
            case TAREFAS -> {
                List<Map<String, Object>> itens = lista(((Map<?, ?>) corpo).get("content"));
                assertThat(itens).extracting(t -> t.get("titulo")).containsExactlyInAnyOrderElementsOf(
                        IntStream.range(0, n).boxed()
                                .flatMap(i -> java.util.stream.Stream.of(
                                        u.prefixo + "Tarefa " + i, u.prefixo + "Filha " + i))
                                .toList());
                itens.forEach(t -> {
                    String titulo = (String) t.get("titulo");
                    conferirNomes(t.get("tags"), "nome", "tag:" + titulo);
                    assertThat(t.get("bloqueada")).isEqualTo(true);
                    if (t.get("parentId") == null) {
                        assertThat(t.get("projetoNome")).isEqualTo("proj:" + titulo);
                        assertThat(t.get("temFilhos")).isEqualTo(true);
                        conferirNomes(t.get("objetivos"), "titulo", "obj:" + titulo);
                        conferirNomes(t.get("esperas"), "alvoTitulo", "alvo:" + titulo);
                    } else {
                        assertThat(t.get("parentTitulo")).isEqualTo(titulo.replace("Filha", "Tarefa"));
                    }
                });
            }
            case HABITOS -> {
                List<Map<String, Object>> itens = lista(((Map<?, ?>) corpo).get("content"));
                conferirTitulos(itens, "titulo", u.prefixo + "Habito ", n);
                itens.forEach(h -> conferirHabito(u, h));
            }
            case HABITOS_DO_DIA -> {
                List<Map<String, Object>> itens = lista(corpo);
                conferirTitulos(itens, "titulo", u.prefixo + "Habito ", n);
                itens.forEach(h -> conferirLembretes(u, h));
            }
            case PANORAMA -> conferirTitulos(lista(corpo), "titulo", u.prefixo + "Habito ", n);
            case PROJETOS -> {
                List<Map<String, Object>> itens = lista(((Map<?, ?>) corpo).get("content"));
                conferirTitulos(itens, "nome", u.prefixo + "Projeto ", n);
                itens.forEach(p -> {
                    String nome = (String) p.get("nome");
                    conferirNomes(p.get("tags"), "nome", "tag:" + nome);
                    conferirNomes(p.get("objetivos"), "titulo", "obj:" + nome);
                    conferirNomes(p.get("esperas"), "alvoTitulo", "alvo:" + nome);
                    assertThat(p.get("bloqueada")).isEqualTo(true);
                });
            }
            case OBJETIVOS -> {
                List<Map<String, Object>> itens = lista(((Map<?, ?>) corpo).get("content"));
                conferirTitulos(itens, "titulo", u.prefixo + "Objetivo ", n);
                itens.forEach(o -> {
                    assertThat(((Map<?, ?>) o.get("progresso")).get("minutosTotais"))
                            .as("progresso com os vínculos").isNotEqualTo(0);
                    assertThat(((Map<?, ?>) o.get("alvo")).get("avanco")).isEqualTo(2);
                });
            }
            case DECIDIR -> {
                List<Map<String, Object>> itens = lista(((Map<?, ?>) corpo).get("content"));
                conferirTitulos(itens, "titulo", u.prefixo + "Decidir ", n);
                itens.forEach(d -> {
                    conferirNomes(d.get("tags"), "nome", "tag:" + d.get("titulo"));
                    assertThat(d.get("projetoId")).isNotNull();
                });
            }
            case EXECUCOES -> {
                List<Map<String, Object>> itens = lista(((Map<?, ?>) corpo).get("itens"));
                conferirBlocos(u, itens, "tarefaResumo", "habitoResumo", n);
            }
            case PLANO -> conferirBlocos(u, lista(((Map<?, ?>) corpo).get("blocos")), "tarefa", "habito", n);
            case CALENDARIO -> conferirCalendario(u, (Map<?, ?>) corpo, n);
            case MARCOS -> conferirTitulos(lista(corpo), "objetivoTitulo", u.prefixo + "Objetivo ", n);
            case SEMANAS_CUMPRIDAS -> {
                Map<?, ?> resposta = (Map<?, ?>) corpo;
                assertThat(resposta.get("total")).isEqualTo(n);
                assertThat(lista(resposta.get("semanas"))).hasSize(26);
                assertThat(lista(resposta.get("semanas")).stream()
                        .filter(s -> Boolean.TRUE.equals(s.get("cumprida")))).hasSize(n);
            }
        }
    }

    private void conferirBlocos(Usuario u, List<Map<String, Object>> itens, String chaveTarefa,
            String chaveHabito, int n) {
        assertThat(itens).hasSize(2 * n);
        List<Map<String, Object>> tarefas = itens.stream()
                .filter(i -> i.get(chaveTarefa) != null).map(i -> mapa(i.get(chaveTarefa))).toList();
        List<Map<String, Object>> habitos = itens.stream()
                .filter(i -> i.get(chaveHabito) != null).map(i -> mapa(i.get(chaveHabito))).toList();

        conferirTitulos(tarefas, "titulo", u.prefixo + "Tarefa ", n);
        tarefas.forEach(t -> {
            assertThat(t.get("projetoNome")).isEqualTo("proj:" + t.get("titulo"));
            // GET /planos não devolve esperas na tarefa resumida; só /execucoes.
            if (chaveTarefa.equals("tarefaResumo")) {
                conferirNomes(t.get("esperas"), "alvoTitulo", "alvo:" + t.get("titulo"));
            }
        });
        assertThat(habitos).extracting(h -> h.get("titulo")).containsExactlyInAnyOrderElementsOf(
                IntStream.range(0, n).mapToObj(i -> u.prefixo + "Habito " + i * 2).toList());
        habitos.forEach(h -> conferirDias(u, h));
    }

    private void conferirCalendario(Usuario u, Map<?, ?> corpo, int n) {
        Map<String, Object> dia = lista(corpo.get("dias")).getFirst();
        List<Map<String, Object>> habitos = lista(dia.get("habitosDoDia"));
        assertThat(habitos).hasSize(n);
        habitos.forEach(h -> conferirLembretes(u, h));
        conferirTitulos(lista(dia.get("tarefasComPrazo")), "titulo", u.prefixo + "Tarefa ", n);
        if (n == 0) {
            assertThat(dia.get("plano")).isNull();
            return;
        }
        List<Map<String, Object>> blocos = lista(mapa(dia.get("plano")).get("blocos"));
        assertThat(blocos).hasSize(2 * n);
        conferirTitulos(blocos.stream().filter(b -> b.get("tarefaId") != null).toList(),
                "titulo", u.prefixo + "Tarefa ", n);
    }

    private static void conferirTitulos(List<Map<String, Object>> itens, String campo, String base, int n) {
        assertThat(itens).extracting(i -> i.get(campo)).containsExactlyInAnyOrderElementsOf(
                IntStream.range(0, n).mapToObj(i -> base + i).toList());
    }

    private static void conferirNomes(Object vinculos, String campo, String esperado) {
        assertThat(lista(vinculos)).extracting(v -> v.get(campo)).containsExactly(esperado);
    }

    private void conferirHabito(Usuario u, Map<String, Object> h) {
        conferirNomes(h.get("tags"), "nome", "tag:" + h.get("titulo"));
        conferirNomes(h.get("objetivos"), "titulo", "obj:" + h.get("titulo"));
        conferirDias(u, h);
        conferirLembretes(u, h);
    }

    private static int indice(Usuario u, Map<String, Object> habito) {
        return Integer.parseInt(((String) habito.get("titulo")).substring((u.prefixo + "Habito ").length()));
    }

    private void conferirDias(Usuario u, Map<String, Object> h) {
        assertThat((List<Object>) h.get("diasSemana")).containsExactlyInAnyOrderElementsOf(
                dias(indice(u, h)).stream().map(d -> (Object) d.name()).toList());
    }

    private void conferirLembretes(Usuario u, Map<String, Object> h) {
        assertThat((List<Object>) h.get("lembretesMinutosAntes"))
                .containsExactlyInAnyOrderElementsOf(List.<Object>copyOf(lembretes(indice(u, h))));
    }

    // ---------- HTTP ----------

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> lista(Object valor) {
        return (List<Map<String, Object>>) valor;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapa(Object valor) {
        return (Map<String, Object>) valor;
    }

    private UUID criarTag(Usuario u, String nome) {
        return criar(u, "/tags", Map.of("nome", nome));
    }

    private UUID criarObjetivo(Usuario u, String titulo) {
        return criar(u, "/objetivos", Map.of("titulo", titulo));
    }

    private UUID criar(Usuario u, String url, Map<String, Object> corpo) {
        ResponseEntity<Object> response = chamar(HttpMethod.POST, url, u, corpo);
        assertThat(response.getStatusCode()).as("POST %s %s", url, response.getBody()).isEqualTo(CREATED);
        return UUID.fromString((String) ((Map<?, ?>) response.getBody()).get("id"));
    }

    private ResponseEntity<Object> chamar(HttpMethod metodo, String url, Usuario u, Object corpo) {
        return restTemplate.exchange(url, metodo, comToken(u.token, corpo), Object.class);
    }

    private static HttpEntity<Object> comToken(String token, Object corpo) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(corpo, headers);
    }

    private Usuario cadastrar(String prefixo) {
        String email = "consultas-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                Map.of("nome", "Dono", "email", email, "senha", SENHA), Map.class)
                .getStatusCode()).isEqualTo(CREATED);
        String token = restTemplate.postForEntity(
                "/auth/login", Map.of("email", email, "senha", SENHA), Map.class)
                .getBody().get("accessToken").toString();
        UUID id = jdbcTemplate.queryForObject("select id from usuario where email = ?", UUID.class, email);
        return new Usuario(token, id, prefixo);
    }
}
