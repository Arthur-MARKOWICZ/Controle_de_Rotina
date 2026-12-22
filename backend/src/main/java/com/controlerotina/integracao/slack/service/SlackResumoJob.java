package com.controlerotina.integracao.slack.service;

import java.time.Clock;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.controlerotina.historico.PeriodoBRT;
import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.integracao.slack.client.SlackClient;
import com.controlerotina.integracao.slack.entity.SituacaoConexaoSlack;
import com.controlerotina.integracao.slack.entity.SlackConexao;
import com.controlerotina.integracao.slack.repository.SlackConexaoRepository;
import com.controlerotina.planner.dto.PlanoResponse;
import com.controlerotina.planner.service.PlanoConsultaService;
import com.controlerotina.shared.exception.SlackAcessoRevogadoException;
import com.controlerotina.shared.exception.SlackCanalRecusadoException;
import com.controlerotina.shared.lock.PostgresAdvisoryLock;

@Component
public class SlackResumoJob {

    static final long LOCK_ENVIO_RESUMO = 419_218_007L;

    /** {@code erro_envio} de qualquer falha que não seja de credencial nem de canal. */
    private static final String FALHA_ENVIO = "falha_envio";

    private static final Logger log = LoggerFactory.getLogger(SlackResumoJob.class);

    private final SlackConexaoRepository repository;
    private final SlackClient client;
    private final TokenCifrador cifrador;
    private final PlanoConsultaService planos;
    private final PostgresAdvisoryLock lock;
    private final Clock clock;

    public SlackResumoJob(
            SlackConexaoRepository repository,
            SlackClient client,
            @Qualifier("slackTokenCifrador") TokenCifrador cifrador,
            PlanoConsultaService planos,
            PostgresAdvisoryLock lock,
            Clock clock
    ) {
        this.repository = repository;
        this.client = client;
        this.cifrador = cifrador;
        this.planos = planos;
        this.lock = lock;
        this.clock = clock;
    }

    @Scheduled(cron = "0 0 7 * * *", zone = PeriodoBRT.ZONE_ID)
    public void enviarResumos() {
        if (!client.disponivel()) {
            return;
        }
        LocalDate hoje = LocalDate.now(clock.withZone(PeriodoBRT.ZONE));
        lock.tryWithLock(LOCK_ENVIO_RESUMO, () -> repository
                .findBySituacaoOrderByCreatedAt(SituacaoConexaoSlack.ATIVA)
                .forEach(conexao -> enviar(conexao, hoje)));
    }

    private void enviar(SlackConexao conexao, LocalDate hoje) {
        try {
            PlanoResponse plano = planos.buscarPorData(conexao.getUsuarioId(), hoje, null).orElse(null);
            // Marcar antes de enviar garante no máximo uma mensagem por dia.
            // shortcut: falha transitória perde o dia; criar fila de reenvio se virar problema.
            if (plano == null || plano.blocos().isEmpty() || repository.marcarEnvio(conexao.getId(), hoje) == 0) {
                return;
            }
            client.enviarMensagem(cifrador.decifrar(conexao.getBotTokenCifrado()),
                    conexao.getCanalId() == null ? conexao.getSlackUserId() : conexao.getCanalId(),
                    SlackResumoFormatter.formatar(plano));
            repository.registrarErro(conexao.getId(), null);
        } catch (SlackAcessoRevogadoException e) {
            repository.revogar(conexao.getId(), conexao.getBotTokenCifrado());
        } catch (SlackCanalRecusadoException e) {
            repository.registrarErro(conexao.getId(), e.getErro());
        } catch (Exception e) {
            log.error("Falha ao enviar o resumo do Slack para usuario {}", conexao.getUsuarioId(), e);
            repository.registrarErro(conexao.getId(), FALHA_ENVIO);
        }
    }
}
