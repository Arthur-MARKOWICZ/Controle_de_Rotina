package com.controlerotina.auth.job;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.controlerotina.auth.service.DispositivoService;
import com.controlerotina.auth.service.RefreshTokenService;
import com.controlerotina.auth.service.SenhaRedefinicaoService;

@Component
public class RefreshTokenLimpezaJob {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenLimpezaJob.class);

    private final RefreshTokenService refreshTokenService;

    private final SenhaRedefinicaoService senhaRedefinicaoService;

    private final DispositivoService dispositivoService;

    public RefreshTokenLimpezaJob(
            RefreshTokenService refreshTokenService,
            SenhaRedefinicaoService senhaRedefinicaoService,
            DispositivoService dispositivoService
    ) {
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
        int autorizacoes = dispositivoService.limparAntigos();
        if (autorizacoes > 0) {
            log.info("Removidas {} autorizações de dispositivo vencidas", autorizacoes);
        }
    }
}
