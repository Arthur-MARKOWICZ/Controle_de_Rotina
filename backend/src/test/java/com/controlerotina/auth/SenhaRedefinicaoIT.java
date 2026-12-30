package com.controlerotina.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.ACCEPTED;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.email.EnviadorEmail;
import com.controlerotina.auth.email.ResumoDiario;
import com.controlerotina.auth.entity.SenhaRedefinicaoToken;
import com.controlerotina.auth.repository.SenhaRedefinicaoTokenRepository;
import com.controlerotina.auth.service.TokenOpaco;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
@Import(SenhaRedefinicaoIT.EmailFalso.class)
class SenhaRedefinicaoIT {

    private static final String SENHA = "Senha@123";
    private static final String NOVA = "Nova@12345";

    record Enviado(String para, String nome, String link) {
    }

    @TestConfiguration
    static class EmailFalso {
        static final ConcurrentLinkedQueue<Enviado> ENVIADOS = new ConcurrentLinkedQueue<>();

        @Bean
        @Primary
        EnviadorEmail enviadorEmailFalso() {
            return new EnviadorEmail() {
                @Override
                public void enviarRedefinicaoSenha(String para, String nome, String link) {
                    ENVIADOS.add(new Enviado(para, nome, link));
                }

                @Override
                public void enviarVerificacaoEmail(String para, String nome, String link) {
                    // Coberto em EmailVerificacaoIT; aqui não pode poluir ENVIADOS.
                }

                @Override
                public void enviarResumoDiario(String para, String nome, ResumoDiario resumo) {
                    throw new UnsupportedOperationException();
                }
            };
        }
    }

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SenhaRedefinicaoTokenRepository tokenRepository;
    @Autowired
    TransactionTemplate transacao;

    private String email;

    @BeforeEach
    void cadastrar() {
        EmailFalso.ENVIADOS.clear();
        email = "rec-" + UUID.randomUUID() + "@email.com";
        assertThat(restTemplate.postForEntity("/usuarios",
                json(Map.of("nome", "Ana <Teste>", "email", email, "senha", SENHA)), Map.class).getStatusCode())
                .isEqualTo(CREATED);
    }

    @Test
    void pedidoDuranteATrocaDeEmailNaoDeveDeixarTokenValidoDoEnderecoAntigo() {
        String novo = "novo-" + email;

        CompletableFuture<ResponseEntity<?>> pedido = durantePendenteTrocaDeEmail(novo, () -> esqueci(email));

        assertThat(pedido.join().getStatusCode()).isEqualTo(ACCEPTED);
        assertThat(tokensPendentes(novo)).isZero();
    }

    @Test
    void redefinirDuranteATrocaDeEmailDeveRecusarSemDeadlockNemConfirmarOEnderecoNovo() throws Exception {
        String novo = "novo-" + email;
        esqueci(email);
        String token = tokenDoEmailPara(email);

        CompletableFuture<ResponseEntity<?>> redefinicao =
                durantePendenteTrocaDeEmail(novo, () -> redefinir(token, NOVA));

        assertThat(redefinicao.join().getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(jdbc.queryForObject("SELECT email_verificado_em IS NULL FROM usuario WHERE email = ?",
                Boolean.class, novo)).isTrue();
    }

    /**
     * Imita o PUT /me parado no meio: usuário travado com o endereço novo, a chamada concorrente disparada e
     * bloqueada, e só então os tokens pendentes invalidados e o commit.
     */
    private CompletableFuture<ResponseEntity<?>> durantePendenteTrocaDeEmail(
            String novo, Supplier<ResponseEntity<?>> concorrente) {
        return transacao.execute(status -> {
            jdbc.update("UPDATE usuario SET email = ? WHERE email = ?", novo, email);
            CompletableFuture<ResponseEntity<?>> chamada = CompletableFuture.supplyAsync(concorrente);
            Instant limite = Instant.now().plusSeconds(10);
            while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) == 0) {
                assertThat(Instant.now()).isBefore(limite);
                LockSupport.parkNanos(20_000_000);
            }
            jdbc.update("""
                    UPDATE senha_redefinicao_token SET used_at = now()
                     WHERE used_at IS NULL AND usuario_id = (SELECT id FROM usuario WHERE email = ?)
                    """, novo);
            return chamada;
        });
    }

    private int tokensPendentes(String doEmail) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM senha_redefinicao_token
                 WHERE used_at IS NULL AND usuario_id = (SELECT id FROM usuario WHERE email = ?)
                """, Integer.class, doEmail);
    }

    @Test
    void deveRodarOFluxoCompletoPedirRedefinirEEntrarComASenhaNova() throws Exception {
        ResponseEntity<Map> login = restTemplate.postForEntity("/auth/login",
                json(Map.of("email", email, "senha", SENHA)), Map.class);
        String refreshAntigo = cookieRefresh(login);

        assertThat(esqueci(email).getStatusCode()).isEqualTo(ACCEPTED);
        String token = tokenDoEmailPara(email);

        assertThat(redefinir(token, NOVA).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(login(email, NOVA).getStatusCode()).isEqualTo(OK);
        assertThat(login(email, SENHA).getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(refresh(refreshAntigo).getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void redefinirDeveDesligarOResumoPorEmail() throws Exception {
        jdbc.update("update usuario set resumo_email = true where email = ?", email);
        esqueci(email);
        String token = tokenDoEmailPara(email);
        assertThat(redefinir("token-inexistente", NOVA).getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(resumoLigado()).isTrue();

        assertThat(redefinir(token, NOVA).getStatusCode()).isEqualTo(NO_CONTENT);

        assertThat(resumoLigado()).isFalse();
    }

    private boolean resumoLigado() {
        return jdbc.queryForObject("select resumo_email from usuario where email = ?", Boolean.class, email);
    }

    @Test
    void deveEnviarLinkComTokenNoFragmentoEGuardarSoOHash() throws Exception {
        esqueci(email);
        Enviado enviado = aguardarEmail(email);

        assertThat(enviado.link()).contains("/redefinir-senha#token=");
        String token = enviado.link().substring(enviado.link().indexOf("#token=") + 7);
        Integer emClaro = jdbc.queryForObject(
                "select count(*) from senha_redefinicao_token where token_hash = ?", Integer.class, token);
        Integer comHash = jdbc.queryForObject(
                "select count(*) from senha_redefinicao_token where token_hash = ?", Integer.class,
                TokenOpaco.hash(token));
        assertThat(emClaro).isZero();
        assertThat(comHash).isEqualTo(1);
        assertThat(enviado.nome()).isEqualTo("Ana <Teste>");
    }

    @Test
    void deveResponder202SemContaENaoEnviarNemCriarToken() throws Exception {
        String inexistente = "nao-existe-" + UUID.randomUUID() + "@email.com";
        Integer antes = jdbc.queryForObject("select count(*) from senha_redefinicao_token", Integer.class);

        ResponseEntity<String> r = esqueci(inexistente);

        assertThat(r.getStatusCode()).isEqualTo(ACCEPTED);
        assertThat(r.getBody()).isNull();
        Thread.sleep(300);
        assertThat(EmailFalso.ENVIADOS).noneMatch(e -> e.para().equals(inexistente));
        assertThat(jdbc.queryForObject("select count(*) from senha_redefinicao_token", Integer.class))
                .isEqualTo(antes);
    }

    @Test
    void deveAceitarEmailComMaiusculasEEspacos() throws Exception {
        assertThat(esqueci("  " + email.toUpperCase() + " ").getStatusCode()).isEqualTo(ACCEPTED);

        assertThat(aguardarEmail(email).para()).isEqualTo(email);
    }

    @Test
    void deveRetornar400ComEmailInvalidoOuAusenteSemEnviar() throws Exception {
        for (String corpo : new String[] {"{\"email\":\"abc\"}", "{}", "{\"email\":\"\"}"}) {
            ResponseEntity<Map> r = restTemplate.postForEntity("/auth/senha/esqueci", jsonCru(corpo), Map.class);
            assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody().get("title")).isEqualTo("Dados inválidos");
        }
        Thread.sleep(200);
        assertThat(EmailFalso.ENVIADOS).isEmpty();
    }

    @Test
    void segundoPedidoEm10sNaoDeveEnviarNemTrocarOToken() throws Exception {
        esqueci(email);
        String primeiro = tokenDoEmailPara(email);

        assertThat(esqueci(email).getStatusCode()).isEqualTo(ACCEPTED);
        Thread.sleep(300);

        assertThat(EmailFalso.ENVIADOS.stream().filter(e -> e.para().equals(email))).hasSize(1);
        assertThat(redefinir(primeiro, NOVA).getStatusCode()).isEqualTo(NO_CONTENT);
    }

    @Test
    void pedidoApos61sDeveEnviarNovoEInvalidarOAnterior() throws Exception {
        esqueci(email);
        String a = tokenDoEmailPara(email);
        envelhecerTokens(61);
        EmailFalso.ENVIADOS.clear();

        esqueci(email);
        String b = tokenDoEmailPara(email);

        assertThat(b).isNotEqualTo(a);
        assertThat(redefinir(a, NOVA).getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(redefinir(b, NOVA).getStatusCode()).isEqualTo(NO_CONTENT);
    }

    @Test
    void tokenInexistenteExpiradoEReutilizadoDevemTerOMesmoErro() throws Exception {
        esqueci(email);
        String usado = tokenDoEmailPara(email);
        assertThat(redefinir(usado, NOVA).getStatusCode()).isEqualTo(NO_CONTENT);

        ResponseEntity<Map> reuso = redefinir(usado, "Outra@12345");
        ResponseEntity<Map> inexistente = redefinir("token-que-nao-existe", NOVA);
        jdbc.update("update senha_redefinicao_token set expires_at = ?, used_at = null",
                Timestamp.from(Instant.now().minusSeconds(1)));
        ResponseEntity<Map> expirado = redefinir(usado, NOVA);

        for (ResponseEntity<Map> r : List.of(reuso, inexistente, expirado)) {
            assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody().get("title")).isEqualTo("Link inválido ou expirado");
        }
        assertThat(login(email, NOVA).getStatusCode()).isEqualTo(OK);
        assertThat(login(email, "Outra@12345").getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void senhaFracaDeveRetornar400ComNovaSenhaEManterOTokenValido() throws Exception {
        esqueci(email);
        String token = tokenDoEmailPara(email);

        ResponseEntity<Map> fraca = redefinir(token, "fraca");

        assertThat(fraca.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(fraca.getBody().get("errors").toString()).contains("novaSenha");
        assertThat(login(email, SENHA).getStatusCode()).isEqualTo(OK);
        assertThat(redefinir(token, NOVA).getStatusCode()).isEqualTo(NO_CONTENT);
    }

    @Test
    void tokenAusenteOuVazioDeveRetornar400() {
        for (String corpo : new String[] {"{\"novaSenha\":\"Nova@12345\"}", "{\"token\":\"\",\"novaSenha\":\"Nova@12345\"}"}) {
            ResponseEntity<Map> r = restTemplate.postForEntity("/auth/senha/redefinir", jsonCru(corpo), Map.class);
            assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody().get("errors").toString()).contains("token");
        }
    }

    @Test
    void duasRequisicoesConcorrentesComOMesmoTokenDevemTerSoUmVencedor() throws Exception {
        esqueci(email);
        String token = tokenDoEmailPara(email);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch largada = new CountDownLatch(1);
        try {
            Callable<Integer> chamada = () -> {
                largada.await();
                return redefinir(token, NOVA).getStatusCode().value();
            };
            Future<Integer> f1 = pool.submit(chamada);
            Future<Integer> f2 = pool.submit(chamada);
            largada.countDown();

            assertThat(List.of(f1.get(), f2.get())).containsExactlyInAnyOrder(204, 400);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void deveGravarELerTokenPeloRepositorioComAMigracaoV38() {
        UUID usuarioId = jdbc.queryForObject("select id from usuario where email = ?", UUID.class, email);
        Instant agora = Instant.now();
        tokenRepository.saveAndFlush(new SenhaRedefinicaoToken(
                UUID.randomUUID(), usuarioId, TokenOpaco.hash("t"), agora.plusSeconds(1800), agora));

        SenhaRedefinicaoToken lido = tokenRepository.findByTokenHash(TokenOpaco.hash("t")).orElseThrow();

        assertThat(lido.getUsuarioId()).isEqualTo(usuarioId);
        assertThat(lido.getUsedAt()).isNull();
    }

    private void envelhecerTokens(int segundos) {
        jdbc.update("update senha_redefinicao_token set created_at = created_at - make_interval(secs => ?)", segundos);
    }

    // ---- helpers

    private Enviado aguardarEmail(String para) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            for (Enviado e : EmailFalso.ENVIADOS) {
                if (e.para().equals(para)) {
                    return e;
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError("e-mail não enviado para " + para);
    }

    private String tokenDoEmailPara(String para) throws InterruptedException {
        Enviado e = null;
        for (int i = 0; i < 100 && e == null; i++) {
            e = EmailFalso.ENVIADOS.stream().filter(x -> x.para().equals(para)).reduce((a, b) -> b).orElse(null);
            if (e == null) {
                Thread.sleep(50);
            }
        }
        assertThat(e).as("e-mail enviado").isNotNull();
        return e.link().substring(e.link().indexOf("#token=") + 7);
    }

    private ResponseEntity<String> esqueci(String valor) {
        return restTemplate.postForEntity("/auth/senha/esqueci", json(Map.of("email", valor)), String.class);
    }

    private ResponseEntity<Map> redefinir(String token, String novaSenha) {
        return restTemplate.postForEntity("/auth/senha/redefinir",
                json(Map.of("token", token, "novaSenha", novaSenha)), Map.class);
    }

    private ResponseEntity<Map> login(String e, String senha) {
        return restTemplate.postForEntity("/auth/login", json(Map.of("email", e, "senha", senha)), Map.class);
    }

    private ResponseEntity<Map> refresh(String refresh) {
        HttpHeaders h = new HttpHeaders();
        h.add(HttpHeaders.COOKIE, "refresh_token=" + refresh);
        return restTemplate.exchange("/auth/refresh", HttpMethod.POST, new HttpEntity<>(h), Map.class);
    }

    private static String cookieRefresh(ResponseEntity<?> r) {
        String cookie = r.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        return cookie.substring("refresh_token=".length(), cookie.indexOf(';'));
    }

    private static HttpEntity<Map<String, String>> json(Map<String, String> body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, h);
    }

    private static HttpEntity<String> jsonCru(String body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, h);
    }
}
