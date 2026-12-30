package com.controlerotina.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import org.junit.jupiter.api.Test;

import com.controlerotina.auth.email.EmailProperties;
import com.controlerotina.auth.email.EnviadorEmail;

class EmailVerificacaoEmailListenerTest {

    private final EnviadorEmail enviador = mock(EnviadorEmail.class);
    private final EmailProperties props = new EmailProperties("k", "a@x.com", "https://app.x.com", null);

    @Test
    void deveEnviarSoAConfirmacaoComOTokenNoFragmento() {
        new EmailVerificacaoEmailListener(enviador, props)
                .aoSolicitar(new EmailVerificacaoSolicitadaEvent("ana@x.com", "Ana", "tok"));

        verify(enviador).enviarVerificacaoEmail("ana@x.com", "Ana", "https://app.x.com/confirmar-email#token=tok");
        verifyNoMoreInteractions(enviador);
    }

    @Test
    void eventoNaoDeveExporOTokenNoToString() {
        assertThat(new EmailVerificacaoSolicitadaEvent("ana@x.com", "Ana", "tok-segredo").toString())
                .doesNotContain("tok-segredo");
    }

    @Test
    void devePropagarFalhaInesperadaDoEnviadorSemEngolir() {
        doThrow(new IllegalStateException("x")).when(enviador).enviarVerificacaoEmail("ana@x.com", "Ana",
                "https://app.x.com/confirmar-email#token=t");

        assertThatThrownBy(() -> new EmailVerificacaoEmailListener(enviador, props)
                .aoSolicitar(new EmailVerificacaoSolicitadaEvent("ana@x.com", "Ana", "t")))
                .isInstanceOf(IllegalStateException.class);
    }
}
