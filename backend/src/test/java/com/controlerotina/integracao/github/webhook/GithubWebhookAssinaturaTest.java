package com.controlerotina.integracao.github.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class GithubWebhookAssinaturaTest {

    private static final String SECRET = "segredo-webhook-teste";
    private static final byte[] CORPO = "{\"action\":\"opened\"}".getBytes(StandardCharsets.UTF_8);

    @Test
    void deveAceitarAssinaturaCorreta() {
        String assinatura = GithubWebhookAssinatura.assinar(CORPO, SECRET);

        assertThat(GithubWebhookAssinatura.valida(CORPO, assinatura, SECRET)).isTrue();
    }

    @Test
    void deveAceitarBodyVazioComAssinaturaCorrespondente() {
        byte[] vazio = new byte[0];
        String assinatura = GithubWebhookAssinatura.assinar(vazio, SECRET);

        assertThat(GithubWebhookAssinatura.valida(vazio, assinatura, SECRET)).isTrue();
    }

    @Test
    void deveAceitarHexComCaixaMista() {
        String assinatura = GithubWebhookAssinatura.assinar(CORPO, SECRET);
        String mista = "sha256=" + assinatura.substring("sha256=".length()).toUpperCase();

        assertThat(GithubWebhookAssinatura.valida(CORPO, mista, SECRET)).isTrue();
    }

    @Test
    void deveAceitarPrefixoSha256ComCaixaMista() {
        String hex = GithubWebhookAssinatura.assinar(CORPO, SECRET).substring("sha256=".length());

        assertThat(GithubWebhookAssinatura.valida(CORPO, "SHA256=" + hex, SECRET)).isTrue();
    }

    @Test
    void deveRejeitarAssinaturaErrada() {
        String assinatura = GithubWebhookAssinatura.assinar(CORPO, SECRET);

        assertThat(GithubWebhookAssinatura.valida(CORPO, assinatura, "outro-secret")).isFalse();
        assertThat(GithubWebhookAssinatura.valida(
                "{\"action\":\"closed\"}".getBytes(StandardCharsets.UTF_8), assinatura, SECRET)).isFalse();
    }

    @Test
    void deveRejeitarAssinaturaAusente() {
        assertThat(GithubWebhookAssinatura.valida(CORPO, null, SECRET)).isFalse();
        assertThat(GithubWebhookAssinatura.valida(CORPO, "  ", SECRET)).isFalse();
        assertThat(GithubWebhookAssinatura.valida(CORPO, "md5=abc", SECRET)).isFalse();
    }

    @Test
    void deveRejeitarSecretVazioOuAusente() {
        String assinatura = GithubWebhookAssinatura.assinar(CORPO, SECRET);

        assertThat(GithubWebhookAssinatura.valida(CORPO, assinatura, null)).isFalse();
        assertThat(GithubWebhookAssinatura.valida(CORPO, assinatura, "")).isFalse();
        assertThat(GithubWebhookAssinatura.valida(CORPO, assinatura, "   ")).isFalse();
    }
}
