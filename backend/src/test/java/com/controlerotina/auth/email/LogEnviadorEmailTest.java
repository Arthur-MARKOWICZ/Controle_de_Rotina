package com.controlerotina.auth.email;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;

class LogEnviadorEmailTest {

    private static final String LINK = "http://x/redefinir-senha#token=segredo";
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(LogEnviadorEmail.class);

    @BeforeEach
    void anexar() {
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void remover() {
        logger.detachAppender(logs);
    }

    private String logado() {
        return logs.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", String::concat);
    }

    @Test
    void deveLogarLinkQuandoPermitido() {
        new LogEnviadorEmail(true).enviarRedefinicaoSenha("a@x.com", "Ana", LINK);

        assertThat(logado()).contains(LINK);
    }

    @Test
    void naoDeveLogarTokenQuandoNaoPermitido() {
        new LogEnviadorEmail(false).enviarRedefinicaoSenha("a@x.com", "Ana", LINK);

        assertThat(logado()).doesNotContain("segredo").contains("NÃO enviado");
    }

    @Test
    void deveLogarLinkDeConfirmacaoQuandoPermitido() {
        new LogEnviadorEmail(true).enviarVerificacaoEmail("a@x.com", "Ana", "http://x/confirmar-email#token=segredo");

        assertThat(logado()).contains("http://x/confirmar-email#token=segredo");
    }

    @Test
    void naoDeveLogarTokenDeConfirmacaoQuandoNaoPermitido() {
        new LogEnviadorEmail(false).enviarVerificacaoEmail("a@x.com", "Ana", "http://x/confirmar-email#token=segredo");

        assertThat(logado()).doesNotContain("segredo").contains("NÃO enviado");
    }

    @Test
    void configDeveLogarLinkSoEmLocalOuTestEUsarResendComChave() {
        EmailConfig config = new EmailConfig();
        EmailProperties semChave = new EmailProperties("", null, null, null);
        RestClient.Builder b = RestClient.builder();

        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        config.enviadorEmail(semChave, b, prod).enviarRedefinicaoSenha("a@x.com", "Ana", LINK);
        assertThat(logado()).doesNotContain("segredo");

        MockEnvironment local = new MockEnvironment();
        local.setActiveProfiles("local");
        config.enviadorEmail(semChave, b, local).enviarRedefinicaoSenha("a@x.com", "Ana", LINK);
        assertThat(logado()).contains("segredo");

        EmailProperties comChave = new EmailProperties("k", "a@x.com", "https://x", null);
        assertThat(config.enviadorEmail(comChave, b, prod)).isInstanceOf(ResendEnviadorEmail.class);
    }
}
