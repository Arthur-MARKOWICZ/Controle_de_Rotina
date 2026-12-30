package com.controlerotina.auth.job;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.controlerotina.auth.service.DispositivoService;
import com.controlerotina.auth.service.EmailVerificacaoService;
import com.controlerotina.auth.service.RefreshTokenService;
import com.controlerotina.auth.service.SenhaRedefinicaoService;

@Component
public class RefreshTokenLimpezaJob {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenLimpezaJob.class);

    private final RefreshTokenService refreshTokenService;

    private final SenhaRedefinicaoService senhaRedefinicaoService;

    private final DispositivoService dispositivoService;

    private final EmailVerificacaoService emailVerificacaoService;

    public RefreshTokenLimpezaJob(
            RefreshTokenService refreshTokenService,
            SenhaRedefinicaoService senhaRedefinicaoService,
            DispositivoService dispositivoService,
            EmailVerificacaoService emailVerificacaoService
    ) {
        this.emailVerificacaoService = emailVerificacaoService;
        this.dispositivoService = dispositivoService;
        this.refreshTokenService = refreshTokenService;
        this.senhaRedefinicaoService = senhaRedefinicaoService;
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "America/Sao_Paulo")
    public void limparTokensAntigos() {
        int removidos = refreshTokenService.limparTokensAntigos();
        if (removidos > 0) {
            log.info("Removidos {} refresh tokens expirados/revogados antigos", removidos);
        }
        int redefinicoes = senhaRedefinicaoService.limparAntigos();
        if (redefinicoes > 0) {
            log.info("Removidos {} tokens de redefinição de senha vencidos/usados antigos", redefinicoes);
        }
        int verificacoes = emailVerificacaoService.limparAntigos();
        if (verificacoes > 0) {
            log.info("Removidos {} tokens de confirmação de e-mail antigos", verificacoes);
        }
        int autorizacoes = dispositivoService.limparAntigos();
        if (autorizacoes > 0) {
            log.info("Removidas {} autorizações de dispositivo vencidas", autorizacoes);
        }
    }
}
