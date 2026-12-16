package com.controlerotina.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

import org.junit.jupiter.api.Test;

import com.controlerotina.auth.email.EmailProperties;
import com.controlerotina.auth.email.EnviadorEmail;

class SenhaRedefinicaoEmailListenerTest {

    private final EnviadorEmail enviador = mock(EnviadorEmail.class);
    private final EmailProperties props = new EmailProperties("k", "a@x.com", "https://app.x.com", null);

    @Test
    void deveEnviarComLinkMontadoComOTokenNoFragmento() {
        new SenhaRedefinicaoEmailListener(enviador, props)
                .aoSolicitar(new SenhaRedefinicaoSolicitadaEvent("ana@x.com", "Ana", "tok"));

        verify(enviador).enviarRedefinicaoSenha("ana@x.com", "Ana", "https://app.x.com/redefinir-senha#token=tok");
    }

    @Test
    void eventoNaoDeveExporOTokenNoToString() {
        assertThat(new SenhaRedefinicaoSolicitadaEvent("ana@x.com", "Ana", "tok-segredo").toString())
                .doesNotContain("tok-segredo");
    }

    @Test
    void devePropagarFalhaInesperadaDoEnviadorSemEngolir() {
        doThrow(new IllegalStateException("x")).when(enviador).enviarRedefinicaoSenha("ana@x.com", "Ana",
                "https://app.x.com/redefinir-senha#token=t");

        assertThatThrownBy(() -> new SenhaRedefinicaoEmailListener(enviador, props)
                .aoSolicitar(new SenhaRedefinicaoSolicitadaEvent("ana@x.com", "Ana", "t")))
                .isInstanceOf(IllegalStateException.class);
    }
}
