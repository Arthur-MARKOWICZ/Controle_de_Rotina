package com.controlerotina.auth.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class EmailPropertiesTest {

    @Test
    void deveMontarLinkComTokenNoFragmento() {
        EmailProperties p = new EmailProperties("k", "Rotina <no-reply@x.com>", "https://app.x.com", null);

        assertThat(p.linkRedefinicao("tok_123")).isEqualTo("https://app.x.com/redefinir-senha#token=tok_123");
    }

    @Test
    void deveIgnorarBarraFinalNaBase() {
        EmailProperties p = new EmailProperties("k", "a@x.com", "https://app.x.com//", null);

        assertThat(p.linkRedefinicao("t")).isEqualTo("https://app.x.com/redefinir-senha#token=t");
    }

    @Test
    void tokenNaoDeveIrParaPathNemQuery() {
        EmailProperties p = new EmailProperties("k", "a@x.com", "https://app.x.com", null);

        assertThat(java.net.URI.create(p.linkRedefinicao("abc")).getRawQuery()).isNull();
        assertThat(java.net.URI.create(p.linkRedefinicao("abc")).getPath()).isEqualTo("/redefinir-senha");
    }

    @Test
    void semChaveDeveFicarInativoESemExigirOutrosCampos() {
        EmailProperties p = new EmailProperties("", null, "", "");

        assertThat(p.resendAtivo()).isFalse();
        assertThat(p.resendUrl()).isEqualTo(EmailProperties.RESEND_URL_PADRAO);
        assertThat(p.linkRedefinicao("t")).isEqualTo("http://localhost:5173/redefinir-senha#token=t");
    }

    @Test
    void comChaveSemRemetenteDeveFalharNaPartida() {
        assertThatThrownBy(() -> new EmailProperties("k", "", "https://app.x.com", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAIL_FROM");
    }

    @Test
    void comChaveSemBaseDeveFalharNaPartida() {
        assertThatThrownBy(() -> new EmailProperties("k", "a@x.com", null, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_BASE_URL");
    }

    @Test
    void toStringNaoDeveExporAChave() {
        EmailProperties p = new EmailProperties("re_segredo", "a@x.com", "https://app.x.com", null);

        assertThat(p.toString()).doesNotContain("re_segredo");
    }
}
