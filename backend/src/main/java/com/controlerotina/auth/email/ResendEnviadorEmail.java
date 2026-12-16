package com.controlerotina.auth.email;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.HtmlUtils;

/**
 * Envio pelo Resend via HTTP. Timeouts vêm de {@code spring.http.clients.*}. Falha é logada só com o status ou o
 * tipo da exceção: nunca o link, o token nem o corpo do e-mail.
 */
public class ResendEnviadorEmail implements EnviadorEmail {

    private static final Logger log = LoggerFactory.getLogger(ResendEnviadorEmail.class);

    private final EmailProperties properties;
    private final RestClient rest;

    public ResendEnviadorEmail(EmailProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.rest = builder.build();
    }

    @Override
    public void enviarRedefinicaoSenha(String para, String nome, String link) {
        String saudacao = HtmlUtils.htmlEscape(nome);
        String html = "<p>Olá, " + saudacao + ".</p>"
                + "<p>Recebemos um pedido para redefinir sua senha. O link vale por 30 minutos e só pode ser usado uma vez:</p>"
                + "<p><a href=\"" + link + "\">Redefinir senha</a></p>"
                + "<p>Se não foi você, ignore este e-mail.</p>";
        String texto = "Olá, " + nome + ".\n\nPara redefinir sua senha (vale por 30 minutos, uso único):\n" + link
                + "\n\nSe não foi você, ignore este e-mail.";
        try {
            rest.post()
                    .uri(properties.resendUrl())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.resendApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "from", properties.from(),
                            "to", List.of(para),
                            "subject", "Redefinição de senha",
                            "html", html,
                            "text", texto))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            log.error("Resend recusou o envio do e-mail de redefinição: status {}", e.getStatusCode().value());
        } catch (RuntimeException e) {
            log.error("Falha ao enviar o e-mail de redefinição: {}", e.getClass().getSimpleName());
        }
    }
}
