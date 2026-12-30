package com.controlerotina.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** `PUT /me/resumo-email` e o desligamento na troca de e-mail. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class ResumoEmailPreferenciaIT {

    private static final String SENHA = "Senha@123";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired TestRestTemplate restTemplate;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transacao;

    private String email;
    private String token;

    @BeforeEach
    void setUp() {
        email = "resumo-" + UUID.randomUUID() + "@email.com";
        token = cadastrarELogar(email);
    }

    @Test
    void contaNovaDeveInformarResumoDesligado() {
        assertThat(chamar(HttpMethod.GET, "/me", token, null).getBody()).containsEntry("resumoEmail", false);
    }

    @Test
    void deveLigarEDesligar() {
        ResponseEntity<Map> ligado = alterar(token, Map.of("ativo", true));

        assertThat(ligado.getStatusCode()).isEqualTo(OK);
        assertThat(ligado.getBody()).containsEntry("resumoEmail", true);
        assertThat(chamar(HttpMethod.GET, "/me", token, null).getBody()).containsEntry("resumoEmail", true);
        assertThat(ligadoNoBanco(email)).isTrue();

        assertThat(alterar(token, Map.of("ativo", false)).getBody()).containsEntry("resumoEmail", false);
        assertThat(ligadoNoBanco(email)).isFalse();
    }

    @Test
    void deveRetornar409AoLigarSemEmailConfirmadoSemMudarNada() {
        jdbc.update("UPDATE usuario SET email_verificado_em = NULL WHERE email = ?", email);

        ResponseEntity<Map> resposta = alterar(token, Map.of("ativo", true));

        assertThat(resposta.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(resposta.getBody()).containsEntry("title", "E-mail não confirmado");
        assertThat(ligadoNoBanco(email)).isFalse();
    }

    @Test
    void deveLigarDepoisDeConfirmarOEmail() {
        jdbc.update("UPDATE usuario SET email_verificado_em = NULL WHERE email = ?", email);
        assertThat(alterar(token, Map.of("ativo", true)).getStatusCode()).isEqualTo(CONFLICT);
        jdbc.update("UPDATE usuario SET email_verificado_em = now() WHERE email = ?", email);

        assertThat(alterar(token, Map.of("ativo", true)).getStatusCode()).isEqualTo(OK);
        assertThat(ligadoNoBanco(email)).isTrue();
    }

    @Test
    void contaNaoConfirmadaComResumoLigadoDevePoderDesligar() {
        jdbc.update("UPDATE usuario SET email_verificado_em = NULL, resumo_email = true WHERE email = ?", email);

        ResponseEntity<Map> resposta = alterar(token, Map.of("ativo", false));

        assertThat(resposta.getStatusCode()).isEqualTo(OK);
        assertThat(ligadoNoBanco(email)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void repetirOMesmoValorNaoDeveSerErro(boolean ativo) {
        alterar(token, Map.of("ativo", ativo));

        ResponseEntity<Map> repetida = alterar(token, Map.of("ativo", ativo));

        assertThat(repetida.getStatusCode()).isEqualTo(OK);
        assertThat(ligadoNoBanco(email)).isEqualTo(ativo);
    }

    @Test
    void corpoSemAtivoDeveRetornar400SemMudarNada() {
        alterar(token, Map.of("ativo", true));

        ResponseEntity<Map> resposta = alterar(token, Map.of());

        assertThat(resposta.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(resposta.getBody()).containsEntry("title", "Dados inválidos");
        assertThat((List<Map<String, Object>>) resposta.getBody().get("errors"))
                .anySatisfy(e -> assertThat(e).containsEntry("property", "ativo"));
        assertThat(ligadoNoBanco(email)).isTrue();
    }

    @Test
    void corpoMalformadoDeveRetornar400SemMudarNada() {
        ResponseEntity<Map> resposta = alterar(token, "{\"ativo\":");

        assertThat(resposta.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(resposta.getBody()).containsEntry("title", "Requisição inválida");
        assertThat(ligadoNoBanco(email)).isFalse();
    }

    @Test
    void semTokenDeveRetornar401SemMudarNada() {
        ResponseEntity<Map> resposta = alterar(null, Map.of("ativo", true));

        assertThat(resposta.getStatusCode()).isEqualTo(UNAUTHORIZED);
        assertThat(resposta.getBody()).containsEntry("title", "Não autorizado");
        assertThat(ligadoNoBanco(email)).isFalse();
    }

    @Test
    void deveValerSoParaAPropriaConta() {
        String outroEmail = "outro-" + UUID.randomUUID() + "@email.com";
        cadastrarELogar(outroEmail);

        alterar(token, Map.of("ativo", true));

        assertThat(ligadoNoBanco(email)).isTrue();
        assertThat(ligadoNoBanco(outroEmail)).isFalse();
    }

    @Test
    void trocarOEmailDeveDesligar() {
        alterar(token, Map.of("ativo", true));
        String novo = "novo-" + UUID.randomUUID() + "@email.com";

        ResponseEntity<Map> resposta = chamar(HttpMethod.PUT, "/me", token, Map.of("senhaAtual", SENHA, "email", novo));

        assertThat(resposta.getStatusCode()).isEqualTo(OK);
        assertThat(resposta.getBody()).containsEntry("resumoEmail", false);
        assertThat(ligadoNoBanco(novo)).isFalse();
    }

    @Test
    void salvarOMesmoEmailComOutraCaixaNaoDeveDesligar() {
        alterar(token, Map.of("ativo", true));

        chamar(HttpMethod.PUT, "/me", token, Map.of("senhaAtual", SENHA, "email", "  " + email.toUpperCase() + " "));

        assertThat(ligadoNoBanco(email)).isTrue();
    }

    @Test
    void trocarSoONomeOuASenhaNaoDeveMudar() {
        alterar(token, Map.of("ativo", true));

        chamar(HttpMethod.PUT, "/me", token, Map.of("senhaAtual", SENHA, "nome", "Outro Nome"));
        assertThat(ligadoNoBanco(email)).isTrue();

        chamar(HttpMethod.PUT, "/me", token, Map.of("senhaAtual", SENHA, "novaSenha", "Nova@12345"));
        assertThat(ligadoNoBanco(email)).isTrue();
    }

    @Test
    void trocaDeEmailRecusadaNaoDeveDesligar() {
        String ocupado = "ocupado-" + UUID.randomUUID() + "@email.com";
        cadastrarELogar(ocupado);
        alterar(token, Map.of("ativo", true));

        ResponseEntity<Map> resposta = chamar(HttpMethod.PUT, "/me", token, Map.of("senhaAtual", SENHA, "email", ocupado));

        assertThat(resposta.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(ligadoNoBanco(email)).isTrue();
    }

    @Test
    void ligarDuranteATrocaDeEmailNaoDeveDeixarLigadoNoEnderecoNovo() {
        String novo = "novo-" + UUID.randomUUID() + "@email.com";

        // Liga e segura o commit até o PUT /me estar parado na linha do usuário.
        CompletableFuture<ResponseEntity<Map>> troca = transacao.execute(status -> {
            jdbc.update("UPDATE usuario SET resumo_email = true WHERE email = ?", email);
            var pedido = CompletableFuture.supplyAsync(
                    () -> chamar(HttpMethod.PUT, "/me", token, Map.of("senhaAtual", SENHA, "email", novo)));
            aguardarBloqueio();
            return pedido;
        });

        assertThat(troca.join().getStatusCode()).isEqualTo(OK);
        assertThat(ligadoNoBanco(novo)).isFalse();
    }

    private void aguardarBloqueio() {
        Instant limite = Instant.now().plusSeconds(10);
        while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) == 0) {
            assertThat(Instant.now()).isBefore(limite);
            LockSupport.parkNanos(20_000_000);
        }
    }

    private ResponseEntity<Map> alterar(String acesso, Object corpo) {
        return chamar(HttpMethod.PUT, "/me/resumo-email", acesso, corpo);
    }

    private boolean ligadoNoBanco(String doEmail) {
        return jdbc.queryForObject("SELECT resumo_email FROM usuario WHERE email = ?", Boolean.class, doEmail);
    }

    private String cadastrarELogar(String novoEmail) {
        assertThat(chamar(HttpMethod.POST, "/usuarios", null,
                Map.of("nome", "Ana", "email", novoEmail, "senha", SENHA)).getStatusCode()).isEqualTo(CREATED);
        // Ligar o resumo exige e-mail confirmado.
        jdbc.update("UPDATE usuario SET email_verificado_em = now() WHERE email = ?", novoEmail);
        return chamar(HttpMethod.POST, "/auth/login", null, Map.of("email", novoEmail, "senha", SENHA))
                .getBody().get("accessToken").toString();
    }

    private ResponseEntity<Map> chamar(HttpMethod metodo, String caminho, String acesso, Object corpo) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (acesso != null) {
            headers.setBearerAuth(acesso);
        }
        return restTemplate.exchange(caminho, metodo, new HttpEntity<>(corpo, headers), Map.class);
    }
}
