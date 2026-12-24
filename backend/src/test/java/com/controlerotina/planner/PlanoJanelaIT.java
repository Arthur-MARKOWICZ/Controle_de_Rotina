package com.controlerotina.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.capacidade.entity.CapacidadeOverride;
import com.controlerotina.capacidade.entity.DiaSemana;
import com.controlerotina.capacidade.repository.CapacidadeOverrideRepository;
import com.controlerotina.habito.entity.Habito;
import com.controlerotina.habito.entity.StatusHabito;
import com.controlerotina.habito.repository.HabitoRepository;
import com.controlerotina.planner.service.PropostaGeracaoService;
import com.controlerotina.tarefa.entity.Prioridade;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;

/** Posicionamento dos blocos nas janelas e {@code POST .../dividir}. */
// O application.yml de teste substitui o principal: repete aqui a propriedade de produção.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.jpa.properties.hibernate.jdbc.time_zone=UTC")
@AutoConfigureTestRestTemplate
@Testcontainers
class PlanoJanelaIT {

    private static final String SENHA = "Senha@123";
    /** Terça, 09:00 BRT. */
    private static final Instant AGORA = Instant.parse("2026-10-20T12:00:00Z");
    private static final LocalDate TERCA = LocalDate.of(2026, 10, 20);
    private static final String NAO_DIVIDE = "Bloco não pode ser dividido";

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
    CapacidadeOverrideRepository overrideRepository;
    @Autowired
    TarefaRepository tarefaRepository;
    @Autowired
    HabitoRepository habitoRepository;
    @Autowired
    PropostaGeracaoService propostaGeracaoService;
    @Autowired
    JdbcTemplate jdbc;

    private Conta eu;

    record Conta(String token, UUID id) {
    }

    @BeforeEach
    void cadastrarELogar() {
        eu = novaConta();
    }

    // ---------------------------------------------------------------- posicionamento

    @Test
    void geracaoDeveEmpilharOsBlocosNaJanela() {
        capacidade(4);
        janelas("19:00-22:00");
        tarefa("A", Prioridade.ALTA, 90);
        tarefa("B", Prioridade.MEDIA, 60);

        assertThat(blocos(gerar()))
                .extracting(b -> b.get("duracaoMinutos"), b -> b.get("horaInicio"), b -> b.get("foraDaJanela"))
                .containsExactly(tuple(90, "19:00", false), tuple(60, "20:30", false));
    }

    /** {@code hibernate.jdbc.time_zone=UTC} não pode deslocar hora de parede em JVM fora de UTC. */
    @Test
    void horariosDevemSerGravadosSemDeslocamentoEmJvmForaDeUtc() {
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
        try {
            capacidade(2);
            janelas("19:00-22:00");
            tarefa("A", Prioridade.ALTA, 90);
            Map<String, Object> plano = gerar();

            assertThat(jdbc.queryForObject(
                    "select inicio || '-' || fim from janela_horario where usuario_id = ?", String.class, eu.id()))
                    .isEqualTo("19:00:00-22:00:00");
            assertThat(jdbc.queryForObject("select hora_inicio::text from bloco_plano where plano_id = ?",
                    String.class, UUID.fromString(plano.get("id").toString())))
                    .isEqualTo("19:00:00");
            assertThat(restTemplate.exchange("/capacidades/janelas", HttpMethod.GET,
                    new HttpEntity<>(headers(eu.token())), List.class).getBody())
                    .containsExactly(Map.of("diaSemana", "TERCA", "inicio", "19:00", "fim", "22:00"));
            assertThat(blocos(buscar(plano)).getFirst()).containsEntry("horaInicio", "19:00");
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    void janelaMenorQueACapacidadeDeveLimitarOsBlocosEInformarOQueFicouFora() {
        capacidade(4);
        janelas("19:00-22:00");
        for (String titulo : List.of("A", "B", "C")) {
            tarefa(titulo, Prioridade.MEDIA, 90);
        }

        assertThat(blocos(gerar()).stream().mapToInt(b -> (Integer) b.get("duracaoMinutos")).sum())
                .isEqualTo(180);
        assertThat(resolvida()).containsEntry("horas", 4).containsEntry("minutosForaDasJanelas", 60);
        assertThat(calendario()).containsEntry("capacidadeMinutos", 180)
                .containsEntry("minutosForaDasJanelas", 60);
    }

    @Test
    void blocoQueNaoCabeEmNenhumaJanelaDeveFicarSemHorarioSemSerDividido() {
        capacidade(2);
        janelas("07:00-08:00", "19:00-20:00");
        tarefa("A", Prioridade.ALTA, 90);

        List<Map<String, Object>> blocos = blocos(gerar());

        assertThat(blocos).hasSize(1);
        assertThat(blocos.getFirst())
                .containsEntry("horaInicio", null)
                .containsEntry("foraDaJanela", true)
                .containsEntry("podeDividir", true)
                .containsEntry("duracaoMinutos", 90);
    }

    @Test
    void usuarioSemJanelasDeveTerOPlanoComoAntes() {
        capacidade(4);
        tarefa("A", Prioridade.ALTA, 90);

        Map<String, Object> plano = gerar();

        assertThat(blocos(plano).getFirst())
                .containsEntry("horaInicio", null)
                .containsEntry("foraDaJanela", false)
                .containsEntry("podeDividir", false);
        assertThat(resolvida()).containsEntry("minutosForaDasJanelas", 0);
        assertThat(calendario()).containsEntry("capacidadeMinutos", 240);
    }

    @Test
    void janelaSoEmOutroDiaDaSemanaNaoDeveAfetarEsteDia() {
        capacidade(4);
        gravarJanelas(eu, List.of(Map.of("diaSemana", "SEGUNDA", "inicio", "19:00", "fim", "20:00")));
        tarefa("A", Prioridade.ALTA, 90);

        assertThat(blocos(gerar()).getFirst())
                .containsEntry("horaInicio", null)
                .containsEntry("foraDaJanela", false);
        assertThat(calendario()).containsEntry("capacidadeMinutos", 240);
    }

    @Test
    void janelasDeOutroUsuarioNaoDevemPosicionarMeusBlocos() {
        capacidade(4);
        gravarJanelas(novaConta(), List.of(Map.of("diaSemana", "TERCA", "inicio", "19:00", "fim", "20:00")));
        tarefa("A", Prioridade.ALTA, 90);

        assertThat(blocos(gerar()).getFirst()).containsEntry("horaInicio", null);
        assertThat(calendario()).containsEntry("capacidadeMinutos", 240);
    }

    @Test
    void mudarAsJanelasNaoDeveRecalcularHorarioDoRascunho() {
        capacidade(2);
        janelas("19:00-21:00");
        tarefa("A", Prioridade.ALTA, 90);
        Map<String, Object> plano = gerar();

        janelas("06:00-08:00");

        assertThat(blocos(buscar(plano)).getFirst()).containsEntry("horaInicio", "19:00");
    }

    @Test
    void adicionarPosicionaNoEspacoLivreERemoverPosicionaOQueEstavaForaSemMexerNosDemais() {
        capacidade(4);
        janelas("19:00-21:00");
        tarefa("A", Prioridade.ALTA, 90);
        Map<String, Object> plano = gerar();
        UUID b = tarefa("B", Prioridade.MEDIA, 60);
        UUID c = tarefa("C", Prioridade.BAIXA, 30);

        assertThat(blocoDa(adicionar(plano, Map.of("tarefaId", b.toString())), b))
                .containsEntry("horaInicio", null).containsEntry("foraDaJanela", true);
        Map<String, Object> comC = adicionar(plano, Map.of("tarefaId", c.toString()));
        assertThat(blocoDa(comC, c)).containsEntry("horaInicio", "20:30");

        Object blocoA = blocos(comC).getFirst().get("id");
        assertThat(chamar(HttpMethod.DELETE, "/planos/" + plano.get("id") + "/blocos/" + blocoA, eu, null)
                .getStatusCode()).isEqualTo(NO_CONTENT);

        Map<String, Object> depois = buscar(plano);
        assertThat(blocoDa(depois, b)).containsEntry("horaInicio", "19:00").containsEntry("foraDaJanela", false);
        assertThat(blocoDa(depois, c)).containsEntry("horaInicio", "20:30");
    }

    @Test
    void mudarJanelaDeDiaAprovadoDeveManterOAprovadoEGerarPropostaEmRascunho() {
        capacidade(2);
        janelas("19:00-21:00");
        tarefa("A", Prioridade.ALTA, 90);
        Map<String, Object> plano = gerar();
        aprovar(plano);

        janelas("06:00-08:00");

        assertThat(blocos(buscar(plano)).getFirst()).containsEntry("horaInicio", "19:00");
        assertThat(buscar(plano)).containsEntry("status", "APROVADO");
        Map<String, Object> corrente = chamar(HttpMethod.GET, "/planos?data=" + TERCA, eu, null).getBody();
        assertThat(corrente).containsEntry("status", "RASCUNHO").containsEntry("propostaPendente", true);
        assertThat(blocos(corrente).getFirst()).containsEntry("horaInicio", "06:00");
    }

    @Test
    void blocoDeExecucaoAvulsaDeveFicarSemHorarioESemAviso() {
        capacidade(2);
        janelas("19:00-21:00");
        UUID habito = habito("Meditar", 30);

        assertThat(chamar(HttpMethod.POST, "/habitos/" + habito + "/iniciar", eu, null).getStatusCode())
                .isEqualTo(CREATED);

        // o plano avulso não aparece em GET /planos: o bloco é lido pela sessão ativa
        Map<String, Object> ativa = chamar(HttpMethod.GET, "/execucoes/ativa", eu, null).getBody();
        assertThat((Map<String, Object>) ativa.get("bloco"))
                .containsEntry("horaInicio", null)
                .containsEntry("foraDaJanela", false);
    }

    @Test
    void calendarioDeveTrazerHorarioEAvisoDoBlocoAprovado() {
        capacidade(2);
        janelas("07:00-08:00", "19:00-20:00");
        tarefa("A", Prioridade.ALTA, 30);
        tarefa("B", Prioridade.MEDIA, 90);
        aprovar(gerar());

        List<Map<String, Object>> blocos = (List<Map<String, Object>>)
                ((Map<String, Object>) calendario().get("plano")).get("blocos");

        assertThat(blocos)
                .extracting(x -> x.get("horaInicio"), x -> x.get("foraDaJanela"))
                .containsExactly(tuple("07:00", false), tuple(null, true));
    }

    // ---------------------------------------------------------------- blocos já concluídos

    @Test
    void propostaNaoDeveReservarHorarioParaBlocoQueOAceiteApaga() {
        capacidade(4);
        janelas("19:00-21:00");
        habito("Meditar", 60);
        Map<String, Object> plano = gerar();
        aprovar(plano);
        concluir(blocos(plano).getFirst());
        UUID b = tarefa("B", Prioridade.MEDIA, 60);

        janelas("19:00-21:00", "23:00-23:30");
        Map<String, Object> proposta = chamar(HttpMethod.GET, "/planos?data=" + TERCA, eu, null).getBody();

        assertThat(blocos(proposta)).hasSize(2);
        assertThat(blocoHabito(proposta))
                .containsEntry("horaInicio", null)
                .containsEntry("foraDaJanela", false);
        assertThat(blocoDa(proposta, b))
                .containsEntry("horaInicio", "20:00")
                .containsEntry("foraDaJanela", false);
    }

    @Test
    void diaAprovadoSemJanelasDeveManterOConcluidoNoRascunho() {
        capacidade(4);
        UUID habito = habito("Meditar", 60);
        Map<String, Object> plano = gerar();
        aprovar(plano);
        concluir(blocos(plano).getFirst());

        propostaGeracaoService.tentarGerarProposta(eu.id(), TERCA);
        Map<String, Object> proposta = chamar(HttpMethod.GET, "/planos?data=" + TERCA, eu, null).getBody();

        assertThat(blocoHabito(proposta)).containsEntry("habitoId", habito.toString());
        Map<String, Object> comB = adicionar(proposta,
                Map.of("tarefaId", tarefa("B", Prioridade.MEDIA, 60).toString()));
        assertThat((List<?>) comB.get("itensNaoAlocados")).isEmpty();
        assertThat(chamar(HttpMethod.POST, "/planos/" + proposta.get("id") + "/blocos", eu,
                Map.of("habitoId", habito.toString())).getStatusCode()).isEqualTo(CONFLICT);
    }

    @Test
    void readicionarConcluidoNoRascunhoNaoDeveDarHorarioNemAvisoEmNenhumAjuste() {
        capacidade(4);
        janelas("19:00-21:00");
        UUID habito = habito("Meditar", 60);
        Map<String, Object> plano = gerar();
        aprovar(plano);
        concluir(blocos(plano).getFirst());
        janelas("19:00-20:00");
        Map<String, Object> proposta = chamar(HttpMethod.GET, "/planos?data=" + TERCA, eu, null).getBody();
        String url = "/planos/" + proposta.get("id") + "/blocos/";
        chamar(HttpMethod.DELETE, url + blocoHabito(proposta).get("id"), eu, null);

        Map<String, Object> comHabito = adicionar(proposta, Map.of("habitoId", habito.toString()));
        assertThat(blocoHabito(comHabito))
                .containsEntry("horaInicio", null)
                .containsEntry("foraDaJanela", false);

        UUID b = tarefa("B", Prioridade.MEDIA, 60);
        Object blocoB = blocoDa(adicionar(proposta, Map.of("tarefaId", b.toString())), b).get("id");
        chamar(HttpMethod.DELETE, url + blocoB, eu, null);
        assertThat(blocoHabito(buscar(proposta)))
                .containsEntry("horaInicio", null)
                .containsEntry("foraDaJanela", false);
    }

    @Test
    void adicionarNoRascunhoNaoDeveUsarOHorarioDoBlocoConcluido() {
        Map<String, Object> proposta = propostaComConcluido("19:00-21:00");
        UUID b = tarefa("B", Prioridade.MEDIA, 60);
        UUID habito = habito("Meditar", 60);

        assertThat(blocoDa(adicionar(proposta, Map.of("tarefaId", b.toString())), b))
                .containsEntry("horaInicio", "20:00");
        assertThat(blocos(adicionar(proposta, Map.of("habitoId", habito.toString()))).getLast())
                .containsEntry("horaInicio", null)
                .containsEntry("foraDaJanela", true);
    }

    @Test
    void removerNoRascunhoNaoDeveReposicionarSobreOBlocoConcluido() {
        Map<String, Object> proposta = propostaComConcluido("19:00-21:00");
        UUID b = tarefa("B", Prioridade.MEDIA, 60);
        UUID c = tarefa("C", Prioridade.BAIXA, 60);
        UUID d = tarefa("D", Prioridade.BAIXA, 60);
        Object blocoB = blocoDa(adicionar(proposta, Map.of("tarefaId", b.toString())), b).get("id");
        adicionar(proposta, Map.of("tarefaId", c.toString()));
        adicionar(proposta, Map.of("tarefaId", d.toString()));

        assertThat(chamar(HttpMethod.DELETE, "/planos/" + proposta.get("id") + "/blocos/" + blocoB, eu, null)
                .getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(blocoDa(buscar(proposta), c)).containsEntry("horaInicio", "20:00");
        assertThat(blocoDa(buscar(proposta), d)).containsEntry("horaInicio", null);
    }

    @Test
    void dividirNoRascunhoNaoDeveUsarOHorarioDoBlocoConcluido() {
        Map<String, Object> proposta = propostaComConcluido("07:00-08:00", "19:00-20:00", "21:00-22:00");
        UUID b = tarefa("B", Prioridade.MEDIA, 90);
        Map<String, Object> comB = adicionar(proposta, Map.of("tarefaId", b.toString()));

        ResponseEntity<Map> r = dividir(eu, proposta.get("id"), blocoDa(comB, b).get("id"));

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(blocos((Map<String, Object>) r.getBody()))
                .extracting(x -> x.get("duracaoMinutos"), x -> x.get("horaInicio"))
                .containsExactly(tuple(60, "19:00"), tuple(30, "21:00"));
    }

    @Test
    void podeDividirNaoDeveContarOHorarioDoBlocoConcluidoComoLivre() {
        Map<String, Object> proposta = propostaComConcluido("07:00-08:00", "19:00-19:30");
        UUID b = tarefa("B", Prioridade.MEDIA, 90);

        Map<String, Object> comB = adicionar(proposta, Map.of("tarefaId", b.toString()));

        assertThat(blocoDa(comB, b)).containsEntry("foraDaJanela", true).containsEntry("podeDividir", false);
        assertNaoDivide(comB, blocos(comB).size() - 1);
    }

    @Test
    void mudarJanelasDeVariosDiasDeveGerarUmaUnicaProposta() {
        capacidade(2);
        overrideRepository.save(new CapacidadeOverride(
                UUID.randomUUID(), eu.id(), TERCA.plusDays(1), 2, true, AGORA, AGORA));
        tarefa("A", Prioridade.ALTA, 90);
        aprovar(gerar()); // aprova a proposta inteira, terça e quarta

        gravarJanelas(eu, List.of(
                Map.of("diaSemana", "TERCA", "inicio", "19:00", "fim", "21:00"),
                Map.of("diaSemana", "QUARTA", "inicio", "19:00", "fim", "21:00")));

        Map<String, Object> terca = chamar(HttpMethod.GET, "/planos?data=" + TERCA, eu, null).getBody();
        Map<String, Object> quarta = chamar(
                HttpMethod.GET, "/planos?data=" + TERCA.plusDays(1), eu, null).getBody();
        assertThat(terca).containsEntry("status", "RASCUNHO").containsEntry("versao", 2);
        assertThat(quarta).containsEntry("status", "RASCUNHO").containsEntry("versao", 2)
                .containsEntry("propostaId", terca.get("propostaId"));
    }

    @Test
    void diaAprovadoForaDaPrimeiraPropostaDeveGanharAPropriaProposta() {
        LocalDate quarta = TERCA.plusDays(1);
        capacidade(2);
        overrideRepository.save(new CapacidadeOverride(
                UUID.randomUUID(), eu.id(), quarta, 2, true, AGORA, AGORA));
        habitoRepository.save(new Habito(UUID.randomUUID(), eu.id(), "Ler", null, 60,
                Set.of(DiaSemana.TERCA, DiaSemana.QUARTA), null, StatusHabito.ATIVO, 0, 0, AGORA, AGORA));
        aprovar(gerar()); // sem tarefa, a proposta de terça não passa de terça
        aprovar(chamar(HttpMethod.POST, "/planos/gerar?data=" + quarta, eu, null).getBody());

        gravarJanelas(eu, List.of(
                Map.of("diaSemana", "TERCA", "inicio", "19:00", "fim", "21:00"),
                Map.of("diaSemana", "QUARTA", "inicio", "07:00", "fim", "09:00")));

        Map<String, Object> terca = chamar(HttpMethod.GET, "/planos?data=" + TERCA, eu, null).getBody();
        Map<String, Object> naQuarta = chamar(HttpMethod.GET, "/planos?data=" + quarta, eu, null).getBody();
        assertThat(terca).containsEntry("status", "RASCUNHO").containsEntry("versao", 2);
        assertThat(blocos(terca).getFirst()).containsEntry("horaInicio", "19:00");
        assertThat(naQuarta).containsEntry("status", "RASCUNHO").containsEntry("versao", 2);
        assertThat(blocos(naQuarta).getFirst()).containsEntry("horaInicio", "07:00");
    }

    // ---------------------------------------------------------------- dividir

    @Test
    void dividirDeveRepartirNosEspacosLivresSemMudarOsOutros() {
        capacidade(2);
        janelas("07:00-08:00", "19:00-20:00");
        UUID a = tarefa("A", Prioridade.ALTA, 30);
        UUID b = tarefa("B", Prioridade.MEDIA, 90);
        Map<String, Object> plano = gerar();
        Map<String, Object> blocoA = blocoDa(plano, a);
        Map<String, Object> fora = blocoDa(plano, b);

        ResponseEntity<Map> r = dividir(eu, plano.get("id"), fora.get("id"));

        assertThat(r.getStatusCode()).isEqualTo(OK);
        List<Map<String, Object>> blocos = blocos(r.getBody());
        assertThat(blocos)
                .extracting(x -> x.get("tarefaId"), x -> x.get("duracaoMinutos"), x -> x.get("horaInicio"),
                        x -> x.get("foraDaJanela"), x -> x.get("podeDividir"))
                .containsExactly(
                        tuple(a.toString(), 30, "07:00", false, false),
                        tuple(b.toString(), 30, "07:30", false, false),
                        tuple(b.toString(), 60, "19:00", false, false));
        assertThat(blocos.getFirst()).isEqualTo(blocoA);
        assertThat(blocos.get(1)).containsEntry("id", fora.get("id"));
        assertThat(blocos).extracting(x -> (Integer) x.get("ordem")).isSorted().doesNotHaveDuplicates();
    }

    @Test
    void executarEConcluirUmaParteNaoDeveConcluirAOutra() {
        Map<String, Object> plano = planoComBlocoFora();
        Map<String, Object> dividido = dividir(eu, plano.get("id"), blocos(plano).getFirst().get("id")).getBody();
        aprovar(dividido);
        List<Map<String, Object>> partes = blocos(dividido);

        ResponseEntity<Map> inicio = chamar(HttpMethod.POST, "/execucoes/iniciar", eu,
                Map.of("blocoId", partes.getFirst().get("id")));
        assertThat(inicio.getStatusCode()).isEqualTo(CREATED);
        assertThat(chamar(HttpMethod.POST, "/execucoes/" + inicio.getBody().get("id") + "/concluir", eu, null)
                .getStatusCode()).isEqualTo(OK);

        ResponseEntity<Map> segunda = chamar(HttpMethod.POST, "/execucoes/iniciar", eu,
                Map.of("blocoId", partes.get(1).get("id")));
        assertThat(segunda.getStatusCode()).isEqualTo(CREATED);
    }

    @Test
    void dividirDuasVezesDeveDividirUmaSoVezE409NaSegunda() {
        Map<String, Object> plano = planoComBlocoFora();
        Object bloco = blocos(plano).getFirst().get("id");
        assertThat(dividir(eu, plano.get("id"), bloco).getStatusCode()).isEqualTo(OK);
        List<Map<String, Object>> depois = blocos(buscar(plano));

        ResponseEntity<Map> segunda = dividir(eu, plano.get("id"), bloco);

        assertThat(segunda.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(segunda.getBody()).containsEntry("title", NAO_DIVIDE);
        assertThat(blocos(buscar(plano))).isEqualTo(depois).hasSize(2);
    }

    @Test
    void divisoesConcorrentesDevemDividirUmaUnicaVez() {
        Map<String, Object> plano = planoComBlocoFora();
        Object bloco = blocos(plano).getFirst().get("id");

        CompletableFuture<ResponseEntity<Map>> a =
                CompletableFuture.supplyAsync(() -> dividir(eu, plano.get("id"), bloco));
        CompletableFuture<ResponseEntity<Map>> b =
                CompletableFuture.supplyAsync(() -> dividir(eu, plano.get("id"), bloco));

        assertThat(List.of(a.join().getStatusCode(), b.join().getStatusCode()))
                .containsExactlyInAnyOrder(OK, CONFLICT);
        assertThat(blocos(buscar(plano))).hasSize(2);
    }

    @Test
    void naoDeveDividirBlocoComHorario() {
        capacidade(2);
        janelas("19:00-21:00");
        tarefa("A", Prioridade.ALTA, 90);

        assertNaoDivide(gerar(), 0);
    }

    @Test
    void naoDeveDividirBlocoDeHabito() {
        capacidade(4);
        janelas("07:00-08:00", "19:00-20:00");
        Map<String, Object> plano = gerar();
        Map<String, Object> comHabito = adicionar(plano, Map.of("habitoId", habito("Longo", 90).toString()));
        assertThat(blocos(comHabito).getFirst())
                .containsEntry("foraDaJanela", true)
                .containsEntry("podeDividir", false);

        assertNaoDivide(comHabito, 0);
    }

    @Test
    void naoDeveDividirSemEspacoLivre() {
        capacidade(4);
        janelas("19:00-20:00");
        tarefa("A", Prioridade.ALTA, 60);
        Map<String, Object> plano = gerar();
        UUID b = tarefa("B", Prioridade.MEDIA, 60);
        Map<String, Object> comB = adicionar(plano, Map.of("tarefaId", b.toString()));
        assertThat(blocoDa(comB, b)).containsEntry("foraDaJanela", true).containsEntry("podeDividir", false);

        assertNaoDivide(comB, 1);
    }

    @Test
    void dividirPlanoAprovadoDeveDar409SemMudarNada() {
        Map<String, Object> plano = planoComBlocoFora();
        aprovar(plano);
        List<Map<String, Object>> antes = blocos(buscar(plano));

        ResponseEntity<Map> r = dividir(eu, plano.get("id"), antes.getFirst().get("id"));

        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody()).containsEntry("title", "Plano não ajustável");
        assertThat(blocos(buscar(plano))).isEqualTo(antes);
    }

    @Test
    void dividirVersaoAntigaDeveDar409() {
        Map<String, Object> antigo = planoComBlocoFora();
        gerar();

        ResponseEntity<Map> r = dividir(eu, antigo.get("id"), blocos(antigo).getFirst().get("id"));

        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody()).containsEntry("title", "Plano não ajustável");
        assertThat(blocos(buscar(antigo))).isEqualTo(blocos(antigo));
    }

    @Test
    void dividirPlanoAlheioOuBlocoInexistenteDeveDar404SemMudarNada() {
        Map<String, Object> plano = planoComBlocoFora();
        Object bloco = blocos(plano).getFirst().get("id");

        ResponseEntity<Map> alheio = dividir(novaConta(), plano.get("id"), bloco);
        ResponseEntity<Map> inexistente = dividir(eu, plano.get("id"), UUID.randomUUID());

        assertThat(alheio.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(alheio.getBody()).containsEntry("title", "Plano não encontrado");
        assertThat(inexistente.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(inexistente.getBody()).containsEntry("title", "Bloco não encontrado");
        assertThat(blocos(buscar(plano))).isEqualTo(blocos(plano));
    }

    @Test
    void dividirSemSessaoDeveDar401() {
        ResponseEntity<Map> r = dividir(new Conta(null, null), UUID.randomUUID(), UUID.randomUUID());

        assertThat(r.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(r.getBody()).containsEntry("title", "Não autorizado");
    }

    // ---------------------------------------------------------------- helpers

    /** Aprova e conclui A (60 min, no primeiro horário) e devolve a proposta gerada ao mudar as janelas. */
    private Map<String, Object> propostaComConcluido(String... faixas) {
        capacidade(4);
        janelas(faixas);
        tarefa("A", Prioridade.ALTA, 60);
        Map<String, Object> plano = gerar();
        aprovar(plano);
        concluir(blocos(plano).getFirst());
        List<String> mudadas = new ArrayList<>(Arrays.asList(faixas));
        mudadas.add("23:00-23:30");
        janelas(mudadas.toArray(String[]::new));
        Map<String, Object> proposta = chamar(HttpMethod.GET, "/planos?data=" + TERCA, eu, null).getBody();
        assertThat(proposta).containsEntry("status", "RASCUNHO");
        return proposta;
    }

    private void concluir(Map<String, Object> bloco) {
        ResponseEntity<Map> inicio = chamar(HttpMethod.POST, "/execucoes/iniciar", eu,
                Map.of("blocoId", bloco.get("id")));
        assertThat(inicio.getStatusCode()).isEqualTo(CREATED);
        assertThat(chamar(HttpMethod.POST, "/execucoes/" + inicio.getBody().get("id") + "/concluir", eu, null)
                .getStatusCode()).isEqualTo(OK);
    }

    private Map<String, Object> planoComBlocoFora() {
        capacidade(2);
        janelas("07:00-08:00", "19:00-20:00");
        tarefa("A", Prioridade.ALTA, 90);
        return gerar();
    }

    private void assertNaoDivide(Map<String, Object> plano, int indice) {
        ResponseEntity<Map> r = dividir(eu, plano.get("id"), blocos(plano).get(indice).get("id"));

        assertThat(r.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(r.getBody()).containsEntry("title", NAO_DIVIDE);
        assertThat(blocos(buscar(plano))).isEqualTo(blocos(plano));
    }

    private void capacidade(int horas) {
        overrideRepository.save(new CapacidadeOverride(
                UUID.randomUUID(), eu.id(), TERCA, horas, true, AGORA, AGORA));
    }

    /** Janelas de terça no formato "HH:mm-HH:mm". */
    private void janelas(String... faixas) {
        gravarJanelas(eu, Arrays.stream(faixas)
                .map(f -> Map.of("diaSemana", "TERCA", "inicio", f.split("-")[0], "fim", f.split("-")[1]))
                .toList());
    }

    private void gravarJanelas(Conta conta, List<Map<String, String>> corpo) {
        assertThat(restTemplate.exchange("/capacidades/janelas", HttpMethod.PUT,
                new HttpEntity<>(corpo, headers(conta.token())), String.class).getStatusCode()).isEqualTo(OK);
    }

    private UUID tarefa(String titulo, Prioridade prioridade, int minutos) {
        return tarefaRepository.save(new Tarefa(UUID.randomUUID(), eu.id(), titulo, "d", prioridade,
                Instant.parse("2026-10-25T15:00:00Z"), StatusTarefa.PENDENTE, minutos, AGORA, AGORA)).getId();
    }

    private UUID habito(String titulo, int minutos) {
        UUID id = UUID.randomUUID();
        habitoRepository.save(new Habito(id, eu.id(), titulo, null, minutos, Set.of(DiaSemana.TERCA), null,
                StatusHabito.ATIVO, 0, 0, AGORA, AGORA));
        return id;
    }

    private Map<String, Object> gerar() {
        ResponseEntity<Map> r = chamar(HttpMethod.POST, "/planos/gerar?data=" + TERCA, eu, null);
        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        return r.getBody();
    }

    private Map<String, Object> buscar(Map<String, Object> plano) {
        return chamar(HttpMethod.GET, "/planos/" + plano.get("id"), eu, null).getBody();
    }

    private Map<String, Object> adicionar(Map<String, Object> plano, Map<String, ?> corpo) {
        ResponseEntity<Map> r = chamar(HttpMethod.POST, "/planos/" + plano.get("id") + "/blocos", eu, corpo);
        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        return r.getBody();
    }

    private void aprovar(Map<String, Object> plano) {
        assertThat(chamar(HttpMethod.POST, "/planos/" + plano.get("id") + "/aprovar", eu, null).getStatusCode())
                .isEqualTo(OK);
    }

    private ResponseEntity<Map> dividir(Conta conta, Object planoId, Object blocoId) {
        return chamar(HttpMethod.POST, "/planos/" + planoId + "/blocos/" + blocoId + "/dividir", conta, null);
    }

    private Map<String, Object> resolvida() {
        ResponseEntity<List> r = restTemplate.exchange(
                "/capacidades/resolvida?dataDe=" + TERCA + "&dataAte=" + TERCA, HttpMethod.GET,
                new HttpEntity<>(headers(eu.token())), List.class);
        return (Map<String, Object>) r.getBody().getFirst();
    }

    private Map<String, Object> calendario() {
        Map<String, Object> body = chamar(
                HttpMethod.GET, "/calendario?dataDe=" + TERCA + "&dataAte=" + TERCA, eu, null).getBody();
        return ((List<Map<String, Object>>) body.get("dias")).getFirst();
    }

    private static Map<String, Object> blocoHabito(Map<String, Object> plano) {
        return blocos(plano).stream()
                .filter(b -> b.get("habitoId") != null)
                .findFirst()
                .orElseThrow();
    }

    private static List<Map<String, Object>> blocos(Map<String, Object> plano) {
        return (List<Map<String, Object>>) plano.get("blocos");
    }

    private static Map<String, Object> blocoDa(Map<String, Object> plano, UUID tarefaId) {
        return blocos(plano).stream()
                .filter(b -> tarefaId.toString().equals(b.get("tarefaId")))
                .findFirst()
                .orElseThrow();
    }

    private ResponseEntity<Map> chamar(HttpMethod metodo, String url, Conta conta, Object corpo) {
        return restTemplate.exchange(url, metodo, new HttpEntity<>(corpo, headers(conta.token())), Map.class);
    }

    private Conta novaConta() {
        String email = "plano-janela-" + UUID.randomUUID() + "@email.com";
        ResponseEntity<Map> cadastro = restTemplate.postForEntity("/usuarios",
                new HttpEntity<>(Map.of("nome", "Ana", "email", email, "senha", SENHA), headers(null)), Map.class);
        assertThat(cadastro.getStatusCode()).isEqualTo(CREATED);
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                new HttpEntity<>(Map.of("email", email, "senha", SENHA), headers(null)), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(OK);
        String token = login.getBody().get("accessToken").toString();
        Object id = restTemplate.exchange("/me", HttpMethod.GET, new HttpEntity<>(headers(token)), Map.class)
                .getBody().get("id");
        return new Conta(token, UUID.fromString(id.toString()));
    }

    private static HttpHeaders headers(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }
}
