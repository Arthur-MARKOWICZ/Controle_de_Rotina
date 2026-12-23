package com.controlerotina.integracao.google.service;

import java.time.Clock;
import java.time.LocalTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;

import com.controlerotina.integracao.IntegracaoStateService;
import com.controlerotina.integracao.google.GoogleCalendarProperties;
import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.integracao.google.client.GoogleCalendarClient;
import com.controlerotina.integracao.google.client.GoogleOAuthClient;
import com.controlerotina.integracao.google.client.TokensGoogle;
import com.controlerotina.integracao.google.dto.StatusIntegracaoGoogleResponse;
import com.controlerotina.integracao.google.dto.UrlConsentimentoGoogleResponse;
import com.controlerotina.integracao.google.entity.GoogleCalendarConexao;
import com.controlerotina.integracao.google.entity.SituacaoConexaoGoogle;
import com.controlerotina.integracao.google.repository.GoogleCalendarConexaoRepository;
import com.controlerotina.integracao.google.repository.GoogleCalendarEventoRepository;
import com.controlerotina.integracao.google.repository.GoogleCalendarOcupacaoRepository;
import com.controlerotina.shared.exception.GoogleAcessoRevogadoException;
import com.controlerotina.shared.exception.GoogleCalendarJaConectadoException;
import com.controlerotina.shared.exception.GoogleCalendarNaoConectadoException;
import com.controlerotina.shared.exception.IntegracaoGoogleIndisponivelException;
import com.controlerotina.shared.exception.JanelaOcupacaoInvalidaException;
import com.controlerotina.shared.exception.PermissaoAgendaNaoConcedidaException;

/**
 * Conexão do usuário com o Google Calendar. As chamadas ao Google ficam fora de transação; a corrida entre
 * duas confirmações é decidida pela constraint única da V35 (traduzida para 409 no {@code ApiExceptionHandler}).
 */
@Service
public class IntegracaoGoogleService {

    public static final String PROVEDOR = "google";
    private static final Logger log = LoggerFactory.getLogger(IntegracaoGoogleService.class);

    private final GoogleCalendarConexaoRepository repository;
    private final GoogleCalendarEventoRepository eventoRepository;
    private final GoogleCalendarOcupacaoRepository ocupacaoRepository;
    private final GoogleOAuthClient oauth;
    private final GoogleCalendarClient calendario;
    private final GoogleCalendarProperties properties;
    private final TokenCifrador cifrador;
    private final IntegracaoStateService stateService;
    private final GoogleCalendarSyncService syncService;
    private final TransactionTemplate escrita;
    private final Clock clock;
    private final EntityManager entityManager;

    public IntegracaoGoogleService(
            GoogleCalendarConexaoRepository repository,
            GoogleCalendarEventoRepository eventoRepository,
            GoogleCalendarOcupacaoRepository ocupacaoRepository,
            GoogleOAuthClient oauth,
            GoogleCalendarClient calendario,
            GoogleCalendarProperties properties,
            @Qualifier("googleTokenCifrador") TokenCifrador cifrador,
            IntegracaoStateService stateService,
            GoogleCalendarSyncService syncService,
            PlatformTransactionManager transactionManager,
            Clock clock,
            EntityManager entityManager
    ) {
        this.repository = repository;
        this.eventoRepository = eventoRepository;
        this.ocupacaoRepository = ocupacaoRepository;
        this.oauth = oauth;
        this.calendario = calendario;
        this.properties = properties;
        this.cifrador = cifrador;
        this.stateService = stateService;
        this.syncService = syncService;
        this.escrita = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.entityManager = entityManager;
    }

    public StatusIntegracaoGoogleResponse status(UUID usuarioId) {
        return StatusIntegracaoGoogleResponse.de(properties.disponivel(),
                repository.findByUsuarioId(usuarioId).orElse(null));
    }

    public UrlConsentimentoGoogleResponse urlConsentimento(UUID usuarioId, boolean ocupacao) {
        exigirDisponivel();
        // Quem já configurou o desconto continua pedindo a leitura ao reconectar.
        boolean lerAgenda = ocupacao || repository.findByUsuarioId(usuarioId)
                .map(c -> c.getOcupacaoInicio() != null).orElse(false);
        return new UrlConsentimentoGoogleResponse(
                oauth.urlConsentimento(stateService.emitir(PROVEDOR, usuarioId), lerAgenda));
    }

    /** Grava a janela, descarta a ocupação da janela anterior e agenda a leitura sem esperar por ela. */
    public StatusIntegracaoGoogleResponse ativarOcupacao(UUID usuarioId, LocalTime inicio, LocalTime fim) {
        if (!fim.isAfter(inicio)) {
            throw new JanelaOcupacaoInvalidaException();
        }
        GoogleCalendarConexao salva = escrita.execute(status -> {
            GoogleCalendarConexao conexao = repository.travarPorUsuarioId(usuarioId)
                    .orElseThrow(GoogleCalendarNaoConectadoException::new);
            if (conexao.getSituacao() != SituacaoConexaoGoogle.ATIVA || !conexao.isPermissaoAgenda()) {
                throw new PermissaoAgendaNaoConcedidaException();
            }
            conexao.definirJanela(inicio, fim);
            ocupacaoRepository.deletarPorConexaoId(conexao.getId());
            return repository.save(conexao);
        });
        syncService.agendar(usuarioId);
        return StatusIntegracaoGoogleResponse.de(properties.disponivel(), salva);
    }

    public void desativarOcupacao(UUID usuarioId) {
        escrita.executeWithoutResult(status -> {
            GoogleCalendarConexao conexao = repository.travarPorUsuarioId(usuarioId)
                    .orElseThrow(GoogleCalendarNaoConectadoException::new);
            conexao.removerJanela();
            repository.save(conexao);
            ocupacaoRepository.deletarPorConexaoId(conexao.getId());
        });
    }

    /**
     * Valida o state, troca o code, garante o calendário dedicado e grava a conexão (nova, ou reativada se
     * estava {@code REVOGADA}). Conexão ativa sem leitura da agenda aceita um consentimento que a conceda. Depois de gravar, dispara a carga inicial sem esperar por ela.
     */
    public StatusIntegracaoGoogleResponse confirmar(UUID usuarioId, String code, String state) {
        exigirDisponivel();
        stateService.validar(PROVEDOR, usuarioId, state);
        GoogleCalendarConexao existente = repository.findByUsuarioId(usuarioId).orElse(null);
        boolean ampliando = existente != null && existente.getSituacao() == SituacaoConexaoGoogle.ATIVA;
        if (ampliando && existente.isPermissaoAgenda()) {
            throw new GoogleCalendarJaConectadoException();
        }

        TokensGoogle tokens = oauth.trocarCodigo(code);
        boolean leAgenda = tokens.concedeu(GoogleOAuthClient.ESCOPO_AGENDA);
        // O token novo substitui o antigo, então precisa continuar podendo escrever no calendário dedicado.
        // Não revogar o token recusado: revogaria o consentimento inteiro.
        if (ampliando && !(leAgenda && tokens.concedeu(GoogleOAuthClient.ESCOPO))) {
            throw new GoogleCalendarJaConectadoException();
        }
        String refreshCifrado = cifrador.cifrar(tokens.refreshToken());
        GoogleCalendarConexao salva;
        if (existente == null) {
            String calendarId = calendario.criarCalendario(tokens.accessToken());
            GoogleCalendarConexao nova = new GoogleCalendarConexao(
                    UUID.randomUUID(), usuarioId, calendarId, refreshCifrado, clock.instant());
            if (leAgenda) {
                nova.concederPermissaoAgenda();
            }
            try {
                salva = repository.saveAndFlush(nova);
            } catch (RuntimeException e) {
                apagarCalendarioOrfao(tokens.accessToken(), calendarId);
                throw e;
            }
        } else {
            salva = reativar(existente, tokens, refreshCifrado, leAgenda);
        }
        try {
            syncService.agendarCargaInicial(usuarioId);
        } catch (RuntimeException e) {
            log.warn("Conexão gravada, mas a carga inicial do Google Calendar não foi agendada: {}",
                    e.getClass().getSimpleName());
        }
        return StatusIntegracaoGoogleResponse.de(true, salva);
    }

    /**
     * Apaga o calendário e revoga o token no Google e só então remove a conexão (os vínculos saem por
     * cascata). Falha do Google mantém tudo. Conexão {@code REVOGADA} (ou token que o Google já recusa)
     * remove só o local.
     */
    public void desconectar(UUID usuarioId) {
        GoogleCalendarConexao conexao = repository.findByUsuarioId(usuarioId)
                .orElseThrow(GoogleCalendarNaoConectadoException::new);
        if (conexao.getSituacao() == SituacaoConexaoGoogle.ATIVA) {
            exigirDisponivel();
            limparNoGoogle(conexao);
        }
        escrita.executeWithoutResult(status -> repository.delete(conexao));
    }

    private GoogleCalendarConexao reativar(GoogleCalendarConexao existente, TokensGoogle tokens, String refreshCifrado,
            boolean leAgenda) {
        String calendarId = existente.getCalendarId();
        boolean calendarioVivo = calendario.calendarioExiste(tokens.accessToken(), calendarId);
        if (!calendarioVivo) {
            calendarId = calendario.criarCalendario(tokens.accessToken());
        }
        String novoCalendarId = calendarId;
        return escrita.execute(status -> {
            if (!calendarioVivo) {
                eventoRepository.deletarPorConexaoId(existente.getId());
            }
            // Relê travando: a janela pode ter mudado enquanto o Google respondia.
            GoogleCalendarConexao atual = repository.travarPorId(existente.getId())
                    .orElseThrow(GoogleCalendarNaoConectadoException::new);
            entityManager.refresh(atual); // com open-in-view a consulta devolve a cópia lida no começo do request
            atual.reativar(novoCalendarId, refreshCifrado);
            if (leAgenda) {
                atual.concederPermissaoAgenda();
            }
            return repository.saveAndFlush(atual);
        });
    }

    private void limparNoGoogle(GoogleCalendarConexao conexao) {
        String refresh = cifrador.decifrar(conexao.getRefreshTokenCifrado());
        try {
            String access = oauth.renovarAccessToken(refresh);
            calendario.apagarCalendario(access, conexao.getCalendarId());
        } catch (GoogleAcessoRevogadoException e) {
            return; // o Google já não reconhece o acesso: nada a apagar nem a revogar lá.
        }
        oauth.revogar(refresh);
    }

    private void apagarCalendarioOrfao(String accessToken, String calendarId) {
        try {
            calendario.apagarCalendario(accessToken, calendarId);
        } catch (RuntimeException e) {
            log.warn("Calendário criado no Google ficou órfão porque a conexão não foi gravada: {}",
                    e.getClass().getSimpleName());
        }
    }

    private void exigirDisponivel() {
        if (!properties.disponivel()) {
            throw new IntegracaoGoogleIndisponivelException();
        }
    }
}
