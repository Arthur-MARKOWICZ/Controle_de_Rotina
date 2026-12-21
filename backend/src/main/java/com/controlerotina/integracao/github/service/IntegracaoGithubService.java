package com.controlerotina.integracao.github.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.controlerotina.integracao.IntegracaoStateService;
import com.controlerotina.integracao.github.GithubAppProperties;
import com.controlerotina.integracao.github.client.GithubAppClient;
import com.controlerotina.integracao.github.client.InstalacaoGithub;
import com.controlerotina.integracao.github.dto.StatusIntegracaoGithubResponse;
import com.controlerotina.integracao.github.dto.UrlGerenciarGithubResponse;
import com.controlerotina.integracao.github.dto.UrlInstalacaoGithubResponse;
import com.controlerotina.integracao.github.entity.GithubInstalacao;
import com.controlerotina.integracao.github.repository.GithubInstalacaoRepository;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.ContaGithubJaConectadaException;
import com.controlerotina.shared.exception.ContaGithubNaoConectadaException;
import com.controlerotina.shared.exception.GithubNaoConectadoException;
import com.controlerotina.shared.exception.InstalacaoGithubJaConectadaException;
import com.controlerotina.shared.exception.InstalacaoGithubNaoEncontradaException;
import com.controlerotina.shared.exception.IntegracaoGithubIndisponivelException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Conexão do usuário com uma instalação do GitHub App. As chamadas ao GitHub ficam fora de transação
 * de escrita; a corrida entre duas confirmações é decidida pelas constraints únicas da V31
 * (traduzidas para 409 no {@code ApiExceptionHandler}).
 */
@Service
public class IntegracaoGithubService {

    public static final String PROVEDOR = "github";

    private final GithubInstalacaoRepository repository;
    private final GithubAppClient client;
    private final GithubAppProperties properties;
    private final IntegracaoStateService stateService;
    private final ProjetoRepository projetoRepository;
    private final TransactionTemplate escrita;
    private final Clock clock;

    public IntegracaoGithubService(
            GithubInstalacaoRepository repository,
            GithubAppClient client,
            GithubAppProperties properties,
            IntegracaoStateService stateService,
            ProjetoRepository projetoRepository,
            PlatformTransactionManager transactionManager,
            Clock clock
    ) {
        this.repository = repository;
        this.client = client;
        this.properties = properties;
        this.stateService = stateService;
        this.projetoRepository = projetoRepository;
        this.escrita = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public StatusIntegracaoGithubResponse status(UUID usuarioId) {
        return StatusIntegracaoGithubResponse.de(client.disponivel(), repository.findByUsuarioId(usuarioId).orElse(null));
    }

    public UrlInstalacaoGithubResponse urlInstalacao(UUID usuarioId) {
        exigirDisponivel();
        String state = stateService.emitir(PROVEDOR, usuarioId);
        return new UrlInstalacaoGithubResponse("https://github.com/apps/" + properties.slug()
                + "/installations/new?state=" + URLEncoder.encode(state, StandardCharsets.UTF_8));
    }

    /**
     * Página da instalação no GitHub. Usa o {@code html_url} da resposta quando é do github.com; senão monta
     * pelo tipo da conta. Instalação removida no GitHub conta como não conectada.
     */
    public UrlGerenciarGithubResponse urlGerenciar(UUID usuarioId) {
        exigirDisponivel();
        GithubInstalacao vinculo = repository.findByUsuarioId(usuarioId).orElseThrow(GithubNaoConectadoException::new);
        InstalacaoGithub instalacao = client.buscarInstalacao(vinculo.getInstallationId())
                .orElseThrow(GithubNaoConectadoException::new);
        String html = instalacao.htmlUrl();
        if (html != null && html.startsWith("https://github.com/")) {
            return new UrlGerenciarGithubResponse(html);
        }
        String modelo = "Organization".equals(instalacao.tipoConta())
                ? "https://github.com/organizations/{login}/settings/installations/{id}"
                : "https://github.com/settings/installations/{id}";
        // O login vem da API do GitHub, mas é codificado no segmento do caminho por segurança.
        String url = UriComponentsBuilder.fromUriString(modelo)
                .encode()
                .buildAndExpand(Map.of("login", instalacao.contaLogin(), "id", instalacao.id()))
                .toUriString();
        return new UrlGerenciarGithubResponse(url);
    }

    public StatusIntegracaoGithubResponse confirmar(UUID usuarioId, long installationId, String state) {
        exigirDisponivel();
        stateService.validar(PROVEDOR, usuarioId, state);

        Optional<GithubInstalacao> doUsuario = repository.findByUsuarioId(usuarioId);
        if (doUsuario.isPresent()) {
            if (doUsuario.get().getInstallationId() == installationId) {
                return StatusIntegracaoGithubResponse.de(true, doUsuario.get());
            }
            throw new ContaGithubJaConectadaException();
        }
        if (repository.findByInstallationId(installationId).isPresent()) {
            throw new InstalacaoGithubJaConectadaException();
        }

        InstalacaoGithub instalacao = client.buscarInstalacao(installationId)
                .orElseThrow(() -> new InstalacaoGithubNaoEncontradaException(installationId));

        GithubInstalacao salva = repository.saveAndFlush(new GithubInstalacao(
                UUID.randomUUID(), usuarioId, installationId, instalacao.contaLogin(), clock.instant()));
        return StatusIntegracaoGithubResponse.de(true, salva);
    }

    /**
     * Desinstala no GitHub e só então, numa transação, desliga o repo de todos os projetos do usuário e
     * apaga o vínculo. Falha do GitHub mantém vínculo e repos.
     */
    public void desconectar(UUID usuarioId) {
        GithubInstalacao instalacao = repository.findByUsuarioId(usuarioId)
                .orElseThrow(ContaGithubNaoConectadaException::new);
        exigirDisponivel();
        client.desinstalar(instalacao.getInstallationId());
        escrita.executeWithoutResult(status -> {
            projetoRepository.desligarReposGithub(usuarioId, clock.instant());
            repository.delete(instalacao);
        });
    }

    private void exigirDisponivel() {
        if (!client.disponivel()) {
            throw new IntegracaoGithubIndisponivelException();
        }
    }
}
