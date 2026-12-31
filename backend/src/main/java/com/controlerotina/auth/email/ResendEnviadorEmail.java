package com.controlerotina.auth.email;

import java.time.format.DateTimeFormatter;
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

    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");
    private static final int MAX_ATRASADAS = 10;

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
        postar(para, "Redefinição de senha", html, texto, "redefinição");
    }

    @Override
    public void enviarVerificacaoEmail(String para, String nome, String link) {
        String aviso = "Se você não criou esta conta, ignore este e-mail.";
        String html = "<p>Olá, " + HtmlUtils.htmlEscape(nome) + ".</p>"
                + "<p>Confirme o seu e-mail. O link vale por 24 horas e só pode ser usado uma vez:</p>"
                + "<p><a href=\"" + link + "\">Confirmar e-mail</a></p>"
                + "<p>" + aviso + "</p>";
        String texto = "Olá, " + umaLinha(nome) + ".\n\nConfirme o seu e-mail (vale por 24 horas, uso único):\n" + link
                + "\n\n" + aviso;
        postar(para, "Confirme o seu e-mail", html, texto, "confirmação");
    }

    @Override
    public void enviarResumoDiario(String para, String nome, ResumoDiario resumo) {
        String dia = DIA_MES.format(resumo.data());
        StringBuilder html = new StringBuilder("<p>Olá, " + HtmlUtils.htmlEscape(nome) + ".</p>");
        StringBuilder texto = new StringBuilder("Olá, " + umaLinha(nome) + ".\n");
        if (!resumo.blocos().isEmpty()) {
            secao(html, texto, "Plano de " + dia, resumo.blocos().stream()
                    .map(b -> b.titulo() + " (" + b.duracaoMinutos() + " min)").toList());
            if (resumo.aguardandoAprovacao()) {
                html.append("<p><em>Plano aguardando sua aprovação.</em></p>");
                texto.append("Plano aguardando sua aprovação.\n");
            }
        }
        if (!resumo.atrasadas().isEmpty()) {
            int total = resumo.atrasadas().size();
            secao(html, texto, "Tarefas atrasadas em " + dia,
                    resumo.atrasadas().subList(0, Math.min(total, MAX_ATRASADAS)));
            if (total > MAX_ATRASADAS) {
                String resto = "E mais " + (total - MAX_ATRASADAS) + ".";
                html.append("<p>").append(resto).append("</p>");
                texto.append(resto).append('\n');
            }
        }
        String link = properties.linkConta();
        html.append("<p><a href=\"" + link + "\">Desligar este resumo</a></p>");
        texto.append("\nPara desligar este resumo: ").append(link);
        postar(para, "Resumo do dia " + dia, html.toString(), texto.toString(), "resumo diário");
    }

    private static void secao(StringBuilder html, StringBuilder texto, String titulo, List<String> itens) {
        html.append("<h3>").append(titulo).append("</h3><ul>");
        texto.append('\n').append(titulo).append(":\n");
        for (String item : itens) {
            String linha = umaLinha(item);
            html.append("<li>").append(HtmlUtils.htmlEscape(linha)).append("</li>");
            texto.append("- ").append(linha).append('\n');
        }
        html.append("</ul>");
    }

    private static String umaLinha(String valor) {
        return valor.replaceAll("\\R", " ");
    }

    private void postar(String para, String assunto, String html, String texto, String tipo) {
        try {
            rest.post()
                    .uri(properties.resendUrl())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.resendApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "from", properties.from(),
                            "to", List.of(para),
                            "subject", assunto,
                            "html", html,
                            "text", texto))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            log.error("Resend recusou o envio do e-mail de {}: status {}", tipo, e.getStatusCode().value());
        } catch (RuntimeException e) {
            log.error("Falha ao enviar o e-mail de {}: {}", tipo, e.getClass().getSimpleName());
        }
    }
}
