package com.controlerotina.auth.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Usado sem {@code RESEND_API_KEY}. O link contém o token, então só é logado quando {@code logarLink} (perfis
 * local/test); nos demais o e-mail não é enviado nem o link vai para o log.
 */
public class LogEnviadorEmail implements EnviadorEmail {

    private static final Logger log = LoggerFactory.getLogger(LogEnviadorEmail.class);

    private final boolean logarLink;

    public LogEnviadorEmail(boolean logarLink) {
        this.logarLink = logarLink;
    }

    @Override
    public void enviarRedefinicaoSenha(String para, String nome, String link) {
        if (logarLink) {
            log.info("E-mail de redefinição (sem RESEND_API_KEY, não enviado) para {}: {}", para, link);
        } else {
            log.warn("E-mail de redefinição NÃO enviado para {}: defina RESEND_API_KEY, MAIL_FROM e APP_BASE_URL.", para);
        }
    }

    @Override
    public void enviarVerificacaoEmail(String para, String nome, String link) {
        if (logarLink) {
            log.info("E-mail de confirmação (sem RESEND_API_KEY, não enviado) para {}: {}", para, link);
        } else {
            log.warn("E-mail de confirmação NÃO enviado para {}: defina RESEND_API_KEY, MAIL_FROM e APP_BASE_URL.", para);
        }
    }

    @Override
    public void enviarResumoDiario(String para, String nome, ResumoDiario resumo) {
        log.warn("Resumo diário NÃO enviado: defina RESEND_API_KEY, MAIL_FROM e APP_BASE_URL.");
    }
}
