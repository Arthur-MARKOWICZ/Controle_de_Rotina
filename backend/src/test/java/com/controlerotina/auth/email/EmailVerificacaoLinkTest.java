package com.controlerotina.auth.email;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailVerificacaoLinkTest {

    @Test
    void deveLevarOTokenSoNoFragmento() {
        EmailProperties props = new EmailProperties(null, null, "https://app.x.com", null);

        assertThat(props.linkVerificacao("tok")).isEqualTo("https://app.x.com/confirmar-email#token=tok");
    }

    @Test
    void naoDeveDuplicarABarraFinalDaBase() {
        EmailProperties props = new EmailProperties(null, null, "https://app.x.com//", null);

        assertThat(props.linkVerificacao("tok")).isEqualTo("https://app.x.com/confirmar-email#token=tok");
    }

    @Test
    void semBaseConfiguradaDeveUsarOFrontLocal() {
        EmailProperties props = new EmailProperties(null, null, "  ", null);

        assertThat(props.linkVerificacao("tok")).isEqualTo("http://localhost:5173/confirmar-email#token=tok");
    }
}
