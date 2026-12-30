package com.controlerotina.auth.job;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.controlerotina.auth.service.DispositivoService;
import com.controlerotina.auth.service.EmailVerificacaoService;
import com.controlerotina.auth.service.RefreshTokenService;
import com.controlerotina.auth.service.SenhaRedefinicaoService;

/**
 * Construtor esperado: (RefreshTokenService, SenhaRedefinicaoService, DispositivoService).
 * RefreshTokenLimpezaJobTest existente precisa passar o terceiro argumento.
 */
@ExtendWith(MockitoExtension.class)
class RefreshTokenLimpezaJobDispositivoTest {

    @Mock RefreshTokenService refreshTokenService;
    @Mock SenhaRedefinicaoService senhaRedefinicaoService;

    @Mock
    EmailVerificacaoService emailVerificacaoService;
    @Mock DispositivoService dispositivoService;

    private RefreshTokenLimpezaJob job;

    @BeforeEach
    void setUp() {
        job = new RefreshTokenLimpezaJob(refreshTokenService, senhaRedefinicaoService, dispositivoService, emailVerificacaoService);
    }

    @Test
    void deveLimparAutorizacoesDeDispositivoJuntoComOsRefresh() {
        when(dispositivoService.limparAntigos()).thenReturn(3);

        job.limparTokensAntigos();

        verify(dispositivoService).limparAntigos();
        verify(refreshTokenService).limparTokensAntigos();
    }

    @Test
    void nenhumaAutorizacaoVencidaNaoDeveLancar() {
        when(dispositivoService.limparAntigos()).thenReturn(0);

        assertThatCode(job::limparTokensAntigos).doesNotThrowAnyException();
    }

    @Test
    void deveRepetirALimpezaACadaExecucao() {
        when(dispositivoService.limparAntigos()).thenReturn(1, 0);

        job.limparTokensAntigos();
        job.limparTokensAntigos();

        verify(dispositivoService, times(2)).limparAntigos();
    }

    @Test
    void devePropagarFalhaDaLimpezaDeDispositivoSemEngolir() {
        when(dispositivoService.limparAntigos()).thenThrow(new IllegalStateException("falha no banco"));

        assertThatThrownBy(job::limparTokensAntigos)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("falha no banco");
    }

    @Test
    void devePermitirNovaExecucaoAposFalha() {
        when(dispositivoService.limparAntigos()).thenThrow(new IllegalStateException("timeout")).thenReturn(0);

        assertThatThrownBy(job::limparTokensAntigos).isInstanceOf(IllegalStateException.class);
        assertThatCode(job::limparTokensAntigos).doesNotThrowAnyException();
    }

    @Test
    void naoDeveLimparAntesDeExecutarOJob() {
        verify(dispositivoService, times(0)).limparAntigos();
    }

    @Test
    void deveManterALimpezaDeRedefinicaoDeSenha() {
        when(senhaRedefinicaoService.limparAntigos()).thenReturn(2);

        job.limparTokensAntigos();

        verify(senhaRedefinicaoService).limparAntigos();
    }
}
