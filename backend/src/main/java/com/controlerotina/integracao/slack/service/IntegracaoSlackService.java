package com.controlerotina.integracao.slack.service;

import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.controlerotina.integracao.IntegracaoStateService;
import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.integracao.slack.client.AcessoSlack;
import com.controlerotina.integracao.slack.client.SlackClient;
import com.controlerotina.integracao.slack.dto.StatusIntegracaoSlackResponse;
import com.controlerotina.integracao.slack.dto.UrlAutorizacaoSlackResponse;
import com.controlerotina.integracao.slack.entity.SituacaoConexaoSlack;
import com.controlerotina.integracao.slack.entity.SlackConexao;
import com.controlerotina.integracao.slack.repository.SlackConexaoRepository;
import com.controlerotina.shared.exception.IntegracaoSlackIndisponivelException;
import com.controlerotina.shared.exception.SlackAcessoRevogadoException;
import com.controlerotina.shared.exception.SlackCanalInvalidoException;
import com.controlerotina.shared.exception.SlackJaConectadoException;
import com.controlerotina.shared.exception.SlackNaoConectadoException;

/**
 * Conexão do usuário com o Slack. As chamadas ao Slack ficam fora de transação; a corrida entre duas
 * confirmações é decidida pela constraint única da V41 (409 no {@code ApiExceptionHandler}).
 */
@Service
public class IntegracaoSlackService {

    public static final String PROVEDOR = "slack";
    static final String MENSAGEM_TESTE =
            "Conexão com o Rotina confirmada. O resumo do dia chega aqui às 07:00.";

    /** Só canais: um {@code U…} abriria DM com outra pessoa. */
    private static final Pattern ID_CANAL = Pattern.compile("[CG][A-Z0-9]{8,}");
    /** Recusado antes de minusculizar, para um ID de pessoa não virar nome de canal. */
    private static final Pattern ID_PESSOA = Pattern.compile("#?[UWD](?=[A-Z]*[0-9])[A-Z0-9]{8,}");
    private static final Pattern NOME_CANAL = Pattern.compile("#?([\\p{Ll}\\p{N}._-]{1,80})");

    private final SlackConexaoRepository repository;
    private final SlackClient client;
    private final TokenCifrador cifrador;
    private final IntegracaoStateService stateService;
    private final Clock clock;

    public IntegracaoSlackService(
            SlackConexaoRepository repository,
            SlackClient client,
            @Qualifier("slackTokenCifrador") TokenCifrador cifrador,
            IntegracaoStateService stateService,
            Clock clock
    ) {
        this.repository = repository;
        this.client = client;
        this.cifrador = cifrador;
        this.stateService = stateService;
        this.clock = clock;
    }

    public StatusIntegracaoSlackResponse status(UUID usuarioId) {
        return StatusIntegracaoSlackResponse.de(client.disponivel(),
                repository.findByUsuarioId(usuarioId).orElse(null));
    }

    public UrlAutorizacaoSlackResponse urlAutorizacao(UUID usuarioId) {
        exigirDisponivel();
        return new UrlAutorizacaoSlackResponse(client.urlAutorizacao(stateService.emitir(PROVEDOR, usuarioId)));
    }

    public StatusIntegracaoSlackResponse confirmar(UUID usuarioId, String code, String state) {
        exigirDisponivel();
        stateService.validar(PROVEDOR, usuarioId, state);
        SlackConexao conexao = repository.findByUsuarioId(usuarioId).orElse(null);
        if (conexao != null && conexao.getSituacao() == SituacaoConexaoSlack.ATIVA) {
            throw new SlackJaConectadoException();
        }
        AcessoSlack acesso = client.trocarCodigo(code);
        String cifrado = cifrador.cifrar(acesso.botToken());
        if (conexao == null) {
            conexao = new SlackConexao(UUID.randomUUID(), usuarioId, acesso.teamId(), acesso.slackUserId(),
                    cifrado, clock.instant());
        } else {
            conexao.reativar(acesso.teamId(), acesso.slackUserId(), cifrado);
        }
        return StatusIntegracaoSlackResponse.de(true, repository.saveAndFlush(conexao));
    }

    /** Envia a mensagem de teste e só grava o destino se ela chegar. */
    public StatusIntegracaoSlackResponse salvarDestino(UUID usuarioId, @Nullable String canal) {
        SlackConexao conexao = repository.findByUsuarioId(usuarioId).orElseThrow(SlackNaoConectadoException::new);
        String destino = canal == null ? null : normalizar(canal);
        exigirDisponivel();
        if (conexao.getSituacao() == SituacaoConexaoSlack.REVOGADA) {
            throw new SlackAcessoRevogadoException();
        }
        String canalId;
        try {
            canalId = client.enviarMensagem(cifrador.decifrar(conexao.getBotTokenCifrado()),
                    destino == null ? conexao.getSlackUserId() : destino, MENSAGEM_TESTE);
        } catch (SlackAcessoRevogadoException e) {
            repository.revogar(conexao.getId(), conexao.getBotTokenCifrado());
            throw e;
        }
        repository.atualizarDestino(conexao.getId(), destino, destino == null ? null : canalId);
        return status(usuarioId);
    }

    /** Só apaga a linha: {@code auth.revoke} desativaria o bot para todos do mesmo workspace. */
    public void desconectar(UUID usuarioId) {
        repository.delete(repository.findByUsuarioId(usuarioId).orElseThrow(SlackNaoConectadoException::new));
    }

    private static String normalizar(String canal) {
        if (ID_CANAL.matcher(canal).matches()) {
            return canal;
        }
        var nome = NOME_CANAL.matcher(canal.toLowerCase(Locale.ROOT));
        if (ID_PESSOA.matcher(canal).matches() || !nome.matches()) {
            throw new SlackCanalInvalidoException();
        }
        return "#" + nome.group(1);
    }

    private void exigirDisponivel() {
        if (!client.disponivel()) {
            throw new IntegracaoSlackIndisponivelException();
        }
    }
}
