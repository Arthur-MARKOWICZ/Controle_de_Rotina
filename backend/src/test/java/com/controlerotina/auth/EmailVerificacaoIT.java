package com.controlerotina.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.ACCEPTED;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.controlerotina.auth.email.EnviadorEmail;
import com.controlerotina.auth.email.ResumoDiario;
import com.controlerotina.auth.entity.OrigemSessao;
import com.controlerotina.auth.job.RefreshTokenLimpezaJob;
import com.controlerotina.auth.jwt.JwtService;
import com.controlerotina.auth.service.TokenOpaco;

/** Ciclo da confirmação de e-mail (change verificar-email-cadastro), com banco real e relógio controlado. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
@Import(EmailVerificacaoIT.Config.class)
class EmailVerificacaoIT {

    private static final String SENHA = "Senha@123";
    private static final String LINK_INVALIDO = "Link inválido ou expirado";

    record Enviado(String para, String nome, String link) {
        String token() {
            return link.substring(link.indexOf("#token=") + 7);
        }
    }

    static final ConcurrentLinkedQueue<Enviado> CONFIRMACOES = new ConcurrentLinkedQueue<>();
    static final ConcurrentLinkedQueue<Enviado> REDEFINICOES = new ConcurrentLinkedQueue<>();
    static volatile boolean provedorFora;

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        Relogio relogio() {
            return new Relogio();
        }

        @Bean
        @Primary
        EnviadorEmail enviadorEmailFalso() {
            return new EnviadorEmail() {
                @Override
                public void enviarRedefinicaoSenha(String para, String nome, String link) {
                    REDEFINICOES.add(new Enviado(para, nome, link));
                }

                @Override
                public void enviarVerificacaoEmail(String para, String nome, String link) {
                    if (provedorFora) {
                        throw new IllegalStateException("provedor fora");
                    }
                    CONFIRMACOES.add(new Enviado(para, nome, link));
                }

                @Override
                public void enviarResumoDiario(String para, String nome, ResumoDiario resumo) {
                    throw new UnsupportedOperationException();
                }
            };
        }
    }

    static class Relogio extends Clock {
        volatile Instant agora = Instant.now().truncatedTo(ChronoUnit.SECONDS);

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

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired Relogio relogio;
    @Autowired JwtService jwtService;
    @Autowired RefreshTokenLimpezaJob limpeza;

    private String email;

    @BeforeEach
    void preparar() {
        relogio.agora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        provedorFora = false;
        CONFIRMACOES.clear();
        REDEFINICOES.clear();
        email = novoEmail();
    }

    // ---- cadastro

    @Test
    void cadastroDeveResponder201NaoConfirmadoEEnviarOLink() throws Exception {
        ResponseEntity<Map> r = cadastrar(email);

        assertThat(r.getStatusCode()).isEqualTo(CREATED);
        assertThat(r.getBody()).containsEntry("emailVerificado", false);
        Enviado enviado = aguardar(email, 1);
        assertThat(enviado.link()).contains("/confirmar-email#token=");
        assertThat(enviado.nome()).isEqualTo("Ana");
    }

    @Test
    void deveGuardarSoOHashDoTokenComOEnderecoEValidadeDe24h() throws Exception {
        cadastrar(email);
        String token = aguardar(email, 1).token();

        Map<String, Object> linha = jdbc.queryForMap(
                "select email, token_hash, expires_at, created_at, used_at from email_verificacao_token where usuario_id = ?",
                id(email));

        assertThat(linha).containsEntry("email", email).containsEntry("token_hash", TokenOpaco.hash(token))
                .containsEntry("used_at", null);
        assertThat(Duration.between(((java.sql.Timestamp) linha.get("created_at")).toInstant(),
                ((java.sql.Timestamp) linha.get("expires_at")).toInstant())).isEqualTo(Duration.ofHours(24));
    }

    @Test
    void provedorForaNaoDeveAlterarARespostaDoCadastro() {
        provedorFora = true;

        assertThat(cadastrar(email).getStatusCode()).isEqualTo(CREATED);
        assertThat(verificado(email)).isFalse();
    }

    @Test
    void contaNaoConfirmadaDeveLogarEUsarAApi() {
        cadastrar(email);
        String acesso = login(email);

        assertThat(chamar(HttpMethod.GET, "/me", acesso, null).getStatusCode()).isEqualTo(OK);
        assertThat(chamar(HttpMethod.GET, "/tarefas", acesso, null).getStatusCode()).isEqualTo(OK);
        assertThat(chamar(HttpMethod.POST, "/projetos", acesso, Map.of("nome", "Casa")).getStatusCode())
                .isEqualTo(CREATED);
    }

    @Test
    void cadastroRecusadoNaoDeveEnviarNemCriarToken() throws Exception {
        cadastrar(email);
        aguardar(email, 1);
        int antes = totalTokens();

        ResponseEntity<Map> duplicado = cadastrar(email);
        ResponseEntity<Map> invalido = chamar(HttpMethod.POST, "/usuarios", null,
                Map.of("nome", "Ana", "email", novoEmail(), "senha", "fraca"));

        assertThat(duplicado.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(invalido.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(invalido.getBody().get("title")).isEqualTo("Dados inválidos");
        semNovosEnvios(1);
        assertThat(totalTokens()).isEqualTo(antes);
    }

    // ---- confirmação

    @Test
    void deveConfirmarSemSessaoSemCorpoNemCookie() throws Exception {
        cadastrar(email);
        String token = aguardar(email, 1).token();

        ResponseEntity<Map> r = confirmar(token);

        assertThat(r.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(r.getBody()).isNull();
        assertThat(r.getHeaders().get(HttpHeaders.SET_COOKIE)).isNull();
        assertThat(verificado(email)).isTrue();
        assertThat(chamar(HttpMethod.GET, "/me", login(email), null).getBody()).containsEntry("emailVerificado", true);
    }

    @Test
    void deveAceitarUmMinutoAntesDeCompletar24h() throws Exception {
        relogio.agora = Instant.parse("2027-01-10T13:00:00Z"); // 10:00 BRT
        cadastrar(email);
        String token = aguardar(email, 1).token();
        relogio.agora = Instant.parse("2027-01-11T12:59:00Z");

        assertThat(confirmar(token).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(verificado(email)).isTrue();
    }

    @Test
    void deveRecusarExatamenteAs24hNaViradaDoAno() throws Exception {
        relogio.agora = Instant.parse("2027-01-01T02:59:59Z"); // 31/12 23:59:59 BRT
        cadastrar(email);
        String token = aguardar(email, 1).token();
        relogio.agora = relogio.agora.plus(Duration.ofHours(24));

        assertLinkInvalido(confirmar(token));
        assertThat(verificado(email)).isFalse();
    }

    @Test
    void tokenInexistenteExpiradoEUsadoDevemTerOMesmoErro() throws Exception {
        cadastrar(email);
        String usado = aguardar(email, 1).token();
        assertThat(confirmar(usado).getStatusCode()).isEqualTo(NO_CONTENT);
        String outro = novoEmail();
        cadastrar(outro);
        String expirado = aguardar(outro, 1).token();

        ResponseEntity<Map> reuso = confirmar(usado);
        ResponseEntity<Map> inexistente = confirmar("token-que-nao-existe");
        relogio.agora = relogio.agora.plus(Duration.ofHours(25));
        ResponseEntity<Map> vencido = confirmar(expirado);

        for (ResponseEntity<Map> r : List.of(reuso, inexistente, vencido)) {
            assertLinkInvalido(r);
        }
        assertThat(verificado(outro)).isFalse();
    }

    @Test
    void tokenAusenteOuVazioDeveRetornar400SemMudarNada() {
        cadastrar(email);

        for (Map<String, String> corpo : List.of(Map.<String, String>of(), Map.of("token", ""))) {
            ResponseEntity<Map> r = chamar(HttpMethod.POST, "/auth/email/confirmar", null, corpo);
            assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
            assertThat(r.getBody().get("title")).isEqualTo("Dados inválidos");
            assertThat(r.getBody().get("errors").toString()).contains("token");
        }
        assertThat(verificado(email)).isFalse();
    }

    @Test
    void novoEnvioDeveInvalidarOTokenAnterior() throws Exception {
        cadastrar(email);
        String a = aguardar(email, 1).token();
        avancar(61);
        assertThat(reenviar(login(email)).getStatusCode()).isEqualTo(ACCEPTED);
        String b = aguardar(email, 2).token();

        assertLinkInvalido(confirmar(a));
        assertThat(confirmar(b).getStatusCode()).isEqualTo(NO_CONTENT);
    }

    @Test
    void tokenDeEnderecoQueDeixouDeSerODaContaNaoDeveConfirmar() throws Exception {
        cadastrar(email);
        String token = aguardar(email, 1).token();
        String novo = novoEmail();
        // Sem passar pela invalidação da troca: cobre a corrida (o token guarda o endereço).
        jdbc.update("update usuario set email = ? where email = ?", novo, email);

        assertLinkInvalido(confirmar(token));
        assertThat(verificado(novo)).isFalse();
    }

    @Test
    void confirmacoesConcorrentesDoMesmoTokenDevemTerSoUmVencedor() throws Exception {
        cadastrar(email);
        String token = aguardar(email, 1).token();

        assertThat(emParalelo(() -> confirmar(token).getStatusCode().value()))
                .containsExactlyInAnyOrder(204, 400);
    }

    @Test
    void tokenDeConfirmacaoNaoDeveRedefinirSenha() throws Exception {
        cadastrar(email);
        String token = aguardar(email, 1).token();

        ResponseEntity<Map> r = chamar(HttpMethod.POST, "/auth/senha/redefinir", null,
                Map.of("token", token, "novaSenha", "Nova@12345"));

        assertLinkInvalido(r);
        login(email);
    }

    // ---- reenvio e limites

    @Test
    void reenvioDeveResponder202EMandarNovoLinkSoParaODono() throws Exception {
        String outro = novoEmail();
        cadastrar(outro);
        aguardar(outro, 1);
        cadastrar(email);
        aguardar(email, 1);
        avancar(60);

        assertThat(reenviar(login(email)).getStatusCode()).isEqualTo(ACCEPTED);

        aguardar(email, 2);
        assertThat(enviadosPara(outro)).hasSize(1);
    }

    @Test
    void reenvioDeContaConfirmadaDeveResponder202SemEnviar() throws Exception {
        cadastrar(email);
        assertThat(confirmar(aguardar(email, 1).token()).getStatusCode()).isEqualTo(NO_CONTENT);
        avancar(61);

        assertThat(reenviar(login(email)).getStatusCode()).isEqualTo(ACCEPTED);
        semNovosEnvios(1);
    }

    @Test
    void reenvioSemLoginDeveRetornar401SemEnviar() throws Exception {
        cadastrar(email);
        aguardar(email, 1);
        avancar(61);

        ResponseEntity<Map> r = reenviar(null);

        assertThat(r.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(r.getBody().get("title")).isEqualTo("Não autorizado");
        semNovosEnvios(1);
    }

    @Test
    void reenvioPorAgenteMcpDeveRetornar403SemEnviar() throws Exception {
        cadastrar(email);
        aguardar(email, 1);
        avancar(61);

        ResponseEntity<Map> r = reenviar(jwtService.emitirAccessToken(id(email), OrigemSessao.MCP));

        assertThat(r.getStatusCode()).isEqualTo(FORBIDDEN);
        assertThat(r.getBody().get("title")).isEqualTo("Agente sem permissão");
        semNovosEnvios(1);
    }

    @Test
    void contaAnteriorSemTokenDevePoderPedirEConfirmar() throws Exception {
        cadastrar(email);
        aguardar(email, 1);
        jdbc.update("delete from email_verificacao_token where usuario_id = ?", id(email));
        CONFIRMACOES.clear();

        assertThat(reenviar(login(email)).getStatusCode()).isEqualTo(ACCEPTED);

        assertThat(confirmar(aguardar(email, 1).token()).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(verificado(email)).isTrue();
    }

    @Test
    void reenvioAntesDe60sDeveRetornar429MantendoOLinkAnterior() throws Exception {
        cadastrar(email);
        String token = aguardar(email, 1).token();
        String acesso = login(email);
        avancar(10);

        assertLimite(reenviar(acesso));
        avancar(49);
        assertLimite(reenviar(acesso));

        semNovosEnvios(1);
        assertThat(confirmar(token).getStatusCode()).isEqualTo(NO_CONTENT);
    }

    @Test
    void sextoEnvioEm24hDeveRetornar429ELiberarDepoisDaJanela() throws Exception {
        cadastrar(email);
        aguardar(email, 1);
        String acesso = login(email);
        for (int envio = 2; envio <= 5; envio++) {
            avancar(61);
            assertThat(reenviar(acesso).getStatusCode()).isEqualTo(ACCEPTED);
            aguardar(email, envio);
        }
        String ultimo = aguardar(email, 5).token();
        avancar(61);

        assertLimite(reenviar(acesso));

        semNovosEnvios(5);
        assertThat(jdbc.queryForObject("select count(*) from email_verificacao_token where token_hash = ? and used_at is null",
                Integer.class, TokenOpaco.hash(ultimo))).isEqualTo(1);
        relogio.agora = relogio.agora.plus(Duration.ofHours(24)).plusSeconds(1);
        assertThat(reenviar(login(email)).getStatusCode()).isEqualTo(ACCEPTED);
        aguardar(email, 6);
    }

    @Test
    void reenviosSimultaneosDevemEnviarUmaVezSo() throws Exception {
        cadastrar(email);
        aguardar(email, 1);
        String acesso = login(email);
        avancar(61);

        assertThat(emParalelo(() -> reenviar(acesso).getStatusCode().value()))
                .containsExactlyInAnyOrder(202, 429);
        aguardar(email, 2);
        semNovosEnvios(2);
    }

    // ---- troca de e-mail

    @Test
    void trocarOEmailLogoAposOCadastroDeveDesconfirmarEEnviarAoNovo() throws Exception {
        cadastrar(email);
        String antigo = aguardar(email, 1).token();
        String novo = novoEmail();
        avancar(10);

        ResponseEntity<Map> r = atualizar(login(email), Map.of("email", novo));

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody()).containsEntry("emailVerificado", false);
        aguardar(novo, 1);
        assertLinkInvalido(confirmar(antigo));
        assertThat(verificado(novo)).isFalse();
    }

    @Test
    void trocarOEmailDeContaConfirmadaDeveExigirNovaConfirmacao() throws Exception {
        cadastrar(email);
        assertThat(confirmar(aguardar(email, 1).token()).getStatusCode()).isEqualTo(NO_CONTENT);
        String novo = novoEmail();

        ResponseEntity<Map> r = atualizar(login(email), Map.of("email", novo));

        assertThat(r.getBody()).containsEntry("emailVerificado", false);
        assertThat(confirmar(aguardar(novo, 1).token()).getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(verificado(novo)).isTrue();
    }

    @Test
    void mesmoEmailNomeOuSenhaNaoDevemMudarOEstadoNemEnviar() throws Exception {
        cadastrar(email);
        assertThat(confirmar(aguardar(email, 1).token()).getStatusCode()).isEqualTo(NO_CONTENT);
        String acesso = login(email);

        atualizar(acesso, Map.of("email", "  " + email.toUpperCase() + " "));
        atualizar(acesso, Map.of("nome", "Outro Nome"));
        atualizar(acesso, Map.of("novaSenha", "Nova@12345"));

        assertThat(verificado(email)).isTrue();
        semNovosEnvios(1);
    }

    @Test
    void trocaRecusadaNaoDeveMudarOEstadoNemEnviar() throws Exception {
        String ocupado = novoEmail();
        cadastrar(ocupado);
        aguardar(ocupado, 1);
        cadastrar(email);
        assertThat(confirmar(aguardar(email, 1).token()).getStatusCode()).isEqualTo(NO_CONTENT);
        String acesso = login(email);
        CONFIRMACOES.clear();

        ResponseEntity<Map> emUso = atualizar(acesso, Map.of("email", ocupado));
        ResponseEntity<Map> senhaErrada = chamar(HttpMethod.PUT, "/me", acesso,
                Map.of("senhaAtual", "Errada@123", "email", novoEmail()));

        assertThat(emUso.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(senhaErrada.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(verificado(email)).isTrue();
        Thread.sleep(300);
        assertThat(CONFIRMACOES).isEmpty();
    }

    @Test
    void trocaAcimaDoTetoDeveSalvarSemEnviar() throws Exception {
        cadastrar(email);
        aguardar(email, 1);
        String acesso = login(email);
        for (int envio = 2; envio <= 5; envio++) {
            avancar(61);
            assertThat(reenviar(acesso).getStatusCode()).isEqualTo(ACCEPTED);
            aguardar(email, envio);
        }
        String novo = novoEmail();

        ResponseEntity<Map> r = atualizar(acesso, Map.of("email", novo));

        assertThat(r.getStatusCode()).isEqualTo(OK);
        assertThat(r.getBody()).containsEntry("email", novo).containsEntry("emailVerificado", false);
        Thread.sleep(300);
        assertThat(enviadosPara(novo)).isEmpty();
    }

    // ---- redefinição de senha

    @Test
    void redefinirASenhaDeveConfirmarOEmail() throws Exception {
        cadastrar(email);
        String redefinicao = pedirRedefinicao(email);

        ResponseEntity<Map> r = redefinir(redefinicao, "Nova@12345");

        assertThat(r.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(verificado(email)).isTrue();
    }

    @Test
    void redefinicaoRecusadaNaoDeveConfirmar() throws Exception {
        cadastrar(email);
        String redefinicao = pedirRedefinicao(email);

        ResponseEntity<Map> fraca = redefinir(redefinicao, "fraca");
        ResponseEntity<Map> invalido = redefinir("token-inexistente", "Nova@12345");

        assertThat(fraca.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(fraca.getBody().get("title")).isEqualTo("Dados inválidos");
        assertLinkInvalido(invalido);
        assertThat(verificado(email)).isFalse();
    }

    @Test
    void linkDeRedefinicaoDoEnderecoAntigoNaoDeveValerAposATroca() throws Exception {
        cadastrar(email);
        String redefinicao = pedirRedefinicao(email);
        String novo = novoEmail();
        assertThat(atualizar(login(email), Map.of("email", novo)).getStatusCode()).isEqualTo(OK);

        assertLinkInvalido(redefinir(redefinicao, "Nova@12345"));
        assertThat(verificado(novo)).isFalse();
    }

    // ---- exportação, limpeza e exclusão

    @Test
    void exportacaoDeveTrazerADataDeConfirmacaoOuNulo() throws Exception {
        cadastrar(email);
        String token = aguardar(email, 1).token();
        String acesso = login(email);
        Map<String, Object> antes = (Map<String, Object>) chamar(HttpMethod.GET, "/me/export", acesso, null)
                .getBody().get("conta");
        assertThat(antes).containsEntry("emailVerificadoEm", null);

        assertThat(confirmar(token).getStatusCode()).isEqualTo(NO_CONTENT);

        Map<String, Object> depois = (Map<String, Object>) chamar(HttpMethod.GET, "/me/export", acesso, null)
                .getBody().get("conta");
        assertThat(depois).containsEntry("emailVerificadoEm", relogio.agora.toString());
    }

    @Test
    void limpezaDeveApagarSoOsTokensComMaisDe7Dias() throws Exception {
        cadastrar(email);
        aguardar(email, 1);
        UUID usuario = id(email);
        relogio.agora = relogio.agora.plus(Duration.ofDays(6));

        limpeza.limparTokensAntigos();
        assertThat(tokensDe(usuario)).isEqualTo(1);

        relogio.agora = relogio.agora.plus(Duration.ofDays(3));
        limpeza.limparTokensAntigos();
        assertThat(tokensDe(usuario)).isZero();
    }

    @Test
    void excluirAContaDeveApagarOsTokens() throws Exception {
        cadastrar(email);
        aguardar(email, 1);
        UUID usuario = id(email);

        assertThat(chamar(HttpMethod.DELETE, "/me", login(email), Map.of("senhaAtual", SENHA)).getStatusCode())
                .isEqualTo(NO_CONTENT);

        assertThat(tokensDe(usuario)).isZero();
    }

    // ---- helpers

    private static String novoEmail() {
        return "ver-" + UUID.randomUUID() + "@email.com";
    }

    private void avancar(long segundos) {
        relogio.agora = relogio.agora.plusSeconds(segundos);
    }

    private ResponseEntity<Map> cadastrar(String para) {
        return chamar(HttpMethod.POST, "/usuarios", null, Map.of("nome", "Ana", "email", para, "senha", SENHA));
    }

    private String login(String para) {
        ResponseEntity<Map> r = chamar(HttpMethod.POST, "/auth/login", null, Map.of("email", para, "senha", SENHA));
        assertThat(r.getStatusCode()).isEqualTo(OK);
        return r.getBody().get("accessToken").toString();
    }

    private ResponseEntity<Map> confirmar(String token) {
        return chamar(HttpMethod.POST, "/auth/email/confirmar", null, Map.of("token", token));
    }

    private ResponseEntity<Map> reenviar(String acesso) {
        return chamar(HttpMethod.POST, "/me/email/verificacao", acesso, null);
    }

    private ResponseEntity<Map> atualizar(String acesso, Map<String, String> campos) {
        Map<String, String> corpo = new java.util.HashMap<>(campos);
        corpo.put("senhaAtual", SENHA);
        return chamar(HttpMethod.PUT, "/me", acesso, corpo);
    }

    private String pedirRedefinicao(String para) throws InterruptedException {
        chamar(HttpMethod.POST, "/auth/senha/esqueci", null, Map.of("email", para));
        for (int i = 0; i < 100; i++) {
            for (Enviado e : REDEFINICOES) {
                if (e.para().equals(para)) {
                    return e.token();
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError("e-mail de redefinição não enviado para " + para);
    }

    private ResponseEntity<Map> redefinir(String token, String novaSenha) {
        return chamar(HttpMethod.POST, "/auth/senha/redefinir", null, Map.of("token", token, "novaSenha", novaSenha));
    }

    private ResponseEntity<Map> chamar(HttpMethod metodo, String caminho, String acesso, Object corpo) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (acesso != null) {
            headers.setBearerAuth(acesso);
        }
        return restTemplate.exchange(caminho, metodo, new HttpEntity<>(corpo, headers), Map.class);
    }

    private List<Enviado> enviadosPara(String para) {
        return CONFIRMACOES.stream().filter(e -> e.para().equals(para)).toList();
    }

    /** Espera o n-ésimo e-mail de confirmação para o endereço (o envio é assíncrono). */
    private Enviado aguardar(String para, int n) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            List<Enviado> enviados = enviadosPara(para);
            if (enviados.size() >= n) {
                return enviados.get(n - 1);
            }
            Thread.sleep(50);
        }
        throw new AssertionError("confirmação " + n + " não enviada para " + para);
    }

    private void semNovosEnvios(int esperado) throws InterruptedException {
        Thread.sleep(300);
        assertThat(enviadosPara(email)).hasSize(esperado);
    }

    private static List<Integer> emParalelo(Callable<Integer> chamada) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch largada = new CountDownLatch(1);
        try {
            Callable<Integer> sincronizada = () -> {
                largada.await();
                return chamada.call();
            };
            Future<Integer> f1 = pool.submit(sincronizada);
            Future<Integer> f2 = pool.submit(sincronizada);
            largada.countDown();
            return List.of(f1.get(), f2.get());
        } finally {
            pool.shutdownNow();
        }
    }

    private static void assertLinkInvalido(ResponseEntity<Map> r) {
        assertThat(r.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(r.getBody().get("title")).isEqualTo(LINK_INVALIDO);
    }

    private static void assertLimite(ResponseEntity<Map> r) {
        assertThat(r.getStatusCode()).isEqualTo(TOO_MANY_REQUESTS);
        assertThat(r.getBody().get("title")).isEqualTo("Muitas tentativas");
    }

    private UUID id(String para) {
        return jdbc.queryForObject("select id from usuario where email = ?", UUID.class, para);
    }

    private boolean verificado(String para) {
        return jdbc.queryForObject("select email_verificado_em is not null from usuario where email = ?",
                Boolean.class, para);
    }

    private int totalTokens() {
        return jdbc.queryForObject("select count(*) from email_verificacao_token", Integer.class);
    }

    private int tokensDe(UUID usuario) {
        return jdbc.queryForObject("select count(*) from email_verificacao_token where usuario_id = ?",
                Integer.class, usuario);
    }
}
