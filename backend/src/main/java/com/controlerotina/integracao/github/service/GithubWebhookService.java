package com.controlerotina.integracao.github.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.controlerotina.integracao.github.GithubAppProperties;
import com.controlerotina.integracao.github.entity.GithubInstalacao;
import com.controlerotina.integracao.github.entity.GithubSugestao;
import com.controlerotina.integracao.github.entity.StatusGithubSugestao;
import com.controlerotina.integracao.github.repository.GithubInstalacaoRepository;
import com.controlerotina.integracao.github.repository.GithubSugestaoRepository;
import com.controlerotina.integracao.github.repository.GithubWebhookDeliveryRepository;
import com.controlerotina.integracao.github.webhook.GithubWebhookAssinatura;
import com.controlerotina.projeto.entity.Projeto;
import com.controlerotina.projeto.entity.StatusProjeto;
import com.controlerotina.projeto.repository.ProjetoRepository;
import com.controlerotina.shared.exception.GithubWebhookAssinaturaInvalidaException;
import com.controlerotina.shared.exception.GithubWebhookRequestInvalidaException;
import com.controlerotina.shared.exception.TarefaBloqueadaException;
import com.controlerotina.tarefa.dto.AtualizarTarefaRequest;
import com.controlerotina.tarefa.entity.StatusTarefa;
import com.controlerotina.tarefa.entity.Tarefa;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.tarefa.service.TarefaExecucaoAvulsaService;
import com.controlerotina.tarefa.service.TarefaService;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Orquestra o webhook do GitHub App: HMAC → delivery idempotente → despacho por evento/action.
 * Handlers só fazem limpeza/escrita local (sem HTTP ao GitHub).
 */
@Service
public class GithubWebhookService {

    static final int MAX_TITULO = 120;
    static final int MAX_CORPO = 2000;
    static final String CORPO_VAZIO = "(sem descrição)";
    /** GitHub {@code issue.author_association}: só estes viram tarefa automática. Case-sensitive. */
    private static final Set<String> AUTORES_CONFIAVEIS = Set.of("OWNER", "MEMBER", "COLLABORATOR");

    private final GithubAppProperties properties;
    private final GithubWebhookDeliveryRepository deliveryRepository;
    private final GithubInstalacaoRepository instalacaoRepository;
    private final ProjetoRepository projetoRepository;
    private final TarefaRepository tarefaRepository;
    private final GithubSugestaoRepository sugestaoRepository;
    private final TarefaService tarefaService;
    private final TarefaExecucaoAvulsaService tarefaExecucaoAvulsaService;
    private final Clock clock;
    private final TransactionTemplate insercaoIsolada;
    private final JsonMapper json = JsonMapper.builder().build();

    public GithubWebhookService(
            GithubAppProperties properties,
            GithubWebhookDeliveryRepository deliveryRepository,
            GithubInstalacaoRepository instalacaoRepository,
            ProjetoRepository projetoRepository,
            TarefaRepository tarefaRepository,
            GithubSugestaoRepository sugestaoRepository,
            TarefaService tarefaService,
            TarefaExecucaoAvulsaService tarefaExecucaoAvulsaService,
            Clock clock,
            PlatformTransactionManager transactionManager
    ) {
        this.properties = properties;
        this.deliveryRepository = deliveryRepository;
        this.instalacaoRepository = instalacaoRepository;
        this.projetoRepository = projetoRepository;
        this.tarefaRepository = tarefaRepository;
        this.sugestaoRepository = sugestaoRepository;
        this.tarefaService = tarefaService;
        this.tarefaExecucaoAvulsaService = tarefaExecucaoAvulsaService;
        this.clock = clock;
        this.insercaoIsolada = new TransactionTemplate(transactionManager);
        this.insercaoIsolada.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public void receber(
            byte[] corpo,
            @Nullable String assinatura,
            @Nullable String deliveryId,
            @Nullable String evento
    ) {
        if (!GithubWebhookAssinatura.valida(corpo, assinatura, properties.webhookSecret())) {
            throw new GithubWebhookAssinaturaInvalidaException();
        }
        if (deliveryId == null || deliveryId.isBlank()) {
            throw new GithubWebhookRequestInvalidaException("Cabeçalho X-GitHub-Delivery é obrigatório.");
        }

        JsonNode raiz;
        try {
            raiz = json.readTree(corpo == null ? new byte[0] : corpo);
        } catch (JacksonException ex) {
            throw new GithubWebhookRequestInvalidaException("JSON do webhook inválido.");
        }
        if (raiz == null || !raiz.isObject()) {
            throw new GithubWebhookRequestInvalidaException("JSON do webhook inválido.");
        }

        if (deliveryRepository.registrarSeNovo(deliveryId.trim(), clock.instant()) == 0) {
            return;
        }

        String action = texto(raiz.get("action"));
        despachar(evento, action, raiz);
    }

    private void despachar(@Nullable String evento, @Nullable String action, JsonNode raiz) {
        if (evento == null || evento.isBlank()) {
            return;
        }
        switch (evento) {
            case "issues" -> {
                if ("opened".equals(action)) {
                    processarIssueAberta(raiz);
                } else if ("closed".equals(action)) {
                    processarIssueFechada(raiz);
                }
            }
            case "installation" -> {
                if ("deleted".equals(action)) {
                    processarInstalacaoDeletada(raiz);
                }
            }
            case "installation_repositories" -> {
                if ("removed".equals(action)) {
                    processarReposRemovidos(raiz);
                }
            }
            default -> {
                // evento desconhecido: no-op (delivery já consumido)
            }
        }
    }

    void processarIssueAberta(JsonNode raiz) {
        JsonNode issue = raiz.get("issue");
        if (issue == null || !issue.isObject()) {
            return;
        }
        if (issue.has("pull_request") && !issue.get("pull_request").isNull()) {
            return;
        }
        if (foiCriadaPeloNossoApp(issue)) {
            return;
        }

        Optional<GithubInstalacao> instalacao = resolverInstalacao(raiz);
        if (instalacao.isEmpty()) {
            return;
        }
        UUID usuarioId = instalacao.get().getUsuarioId();

        JsonNode repository = raiz.get("repository");
        if (repository == null || !repository.isObject()) {
            return;
        }
        Long repoId = longo(repository.get("id"));
        if (repoId == null) {
            return;
        }
        String fullName = texto(repository.get("full_name"));
        Optional<Projeto> projetoOpt = projetoRepository.findByUsuarioIdAndGithubRepoId(usuarioId, repoId);
        if (projetoOpt.isEmpty()) {
            return;
        }
        Projeto projeto = projetoOpt.get();
        sincronizarNomeRepo(projeto, fullName);

        Long issueId = longo(issue.get("id"));
        Integer numero = inteiro(issue.get("number"));
        String url = texto(issue.get("html_url"));
        if (issueId == null || numero == null || url == null || url.isBlank()) {
            return;
        }

        String repoNormalizado = projeto.getGithubRepo();
        if (repoNormalizado == null) {
            return;
        }
        if (tarefaJaLigada(usuarioId, issueId, repoNormalizado, numero)) {
            return;
        }
        if (sugestaoRepository.existsByUsuarioIdAndGithubIssueId(usuarioId, issueId)) {
            return;
        }

        String titulo = truncar(textoOuVazio(issue.get("title")), MAX_TITULO);
        String corpoBruto = textoOuVazio(issue.get("body"));
        String corpo = corpoBruto.isBlank() ? CORPO_VAZIO : truncar(corpoBruto, MAX_CORPO);

        if (projeto.isGithubCriarTarefaAuto() && projeto.getStatus() == StatusProjeto.ATIVO
                && autorConfiavel(issue)) {
            criarTarefaDireto(usuarioId, projeto, repoNormalizado, numero, issueId, url, titulo, corpo);
            return;
        }

        sugestaoRepository.save(new GithubSugestao(
                UUID.randomUUID(),
                usuarioId,
                projeto.getId(),
                repoNormalizado,
                numero,
                issueId,
                titulo,
                corpo,
                truncar(url, 500),
                clock.instant()
        ));
    }

    /**
     * Grava a tarefa vinculada direto no repositório (nunca por {@code TarefaService.criar}, para não publicar
     * {@code TarefaCriadaEvent} e disparar a issue de volta). O INSERT roda em transação própria
     * ({@code REQUIRES_NEW}) com flush: numa corrida entre dois deliveries da mesma issue, o índice único de
     * vínculo (V30) barra o segundo, essa transação interna dá rollback e a exceção é tratada aqui como
     * "já existe". Sem a fronteira própria, a violação marcaria a transação de {@link #receber} como
     * rollback-only (perdendo o registro do delivery e devolvendo 500).
     */
    private void criarTarefaDireto(
            UUID usuarioId, Projeto projeto, String repo, int numero, long issueId,
            String url, String titulo, String corpo
    ) {
        try {
            insercaoIsolada.executeWithoutResult(status -> tarefaRepository.saveAndFlush(
                    TarefaGithubFactory.vinculada(
                            usuarioId, projeto.getId(), titulo, corpo,
                            TarefaGithubFactory.PRIORIDADE_DEFAULT, TarefaGithubFactory.DURACAO_MINUTOS_DEFAULT,
                            tarefaRepository.findMaxOrdemIrmaos(usuarioId, null) + 1,
                            repo, numero, truncar(url, 500), issueId, clock.instant())));
        } catch (DataIntegrityViolationException ex) {
            // outro delivery da mesma issue venceu a corrida: a tarefa vinculada já existe
        }
    }

    void processarIssueFechada(JsonNode raiz) {
        JsonNode issue = raiz.get("issue");
        if (issue == null || !issue.isObject()) {
            return;
        }
        if (issue.has("pull_request") && !issue.get("pull_request").isNull()) {
            return;
        }

        Optional<GithubInstalacao> instalacao = resolverInstalacao(raiz);
        if (instalacao.isEmpty()) {
            return;
        }
        UUID usuarioId = instalacao.get().getUsuarioId();

        Long issueId = longo(issue.get("id"));
        Integer numero = inteiro(issue.get("number"));
        JsonNode repository = raiz.get("repository");
        String fullName = repository != null && repository.isObject()
                ? texto(repository.get("full_name"))
                : null;
        String repoNormalizado = fullName == null || fullName.isBlank()
                ? null
                : fullName.trim().toLowerCase(Locale.ROOT);

        if (issueId == null && (numero == null || repoNormalizado == null)) {
            return;
        }

        if (repository != null && repository.isObject()) {
            Long repoId = longo(repository.get("id"));
            if (repoId != null) {
                projetoRepository.findByUsuarioIdAndGithubRepoId(usuarioId, repoId)
                        .ifPresent(projeto -> sincronizarNomeRepo(projeto, fullName));
            }
        }

        Optional<Tarefa> encontrada = Optional.empty();
        if (issueId != null) {
            encontrada = tarefaRepository.findByUsuarioIdAndGithubIssueIdAndDeletedAtIsNull(usuarioId, issueId);
        }
        if (encontrada.isEmpty() && repoNormalizado != null && numero != null) {
            encontrada = tarefaRepository.findByUsuarioIdAndGithubRepoAndGithubIssueNumeroAndDeletedAtIsNull(
                    usuarioId, repoNormalizado, numero);
        }
        if (encontrada.isEmpty()) {
            return;
        }

        Tarefa tarefa = encontrada.get();
        // CANCELADA: fechar a issue não desfaz o cancelamento do usuário
        if (tarefa.getStatus() == StatusTarefa.FINALIZADA || tarefa.getStatus() == StatusTarefa.CANCELADA) {
            return;
        }

        if (tarefaExecucaoAvulsaService.concluirRestante(usuarioId, tarefa.getId()).isPresent()) {
            return;
        }
        try {
            tarefaService.atualizar(usuarioId, tarefa.getId(), requestSomenteFinalizada());
        } catch (TarefaBloqueadaException ex) {
            // espera / conflito previsível: 2xx sem mudar estado (delivery já consumido)
        }
    }

    private static AtualizarTarefaRequest requestSomenteFinalizada() {
        return new AtualizarTarefaRequest(
                null, null, null, null, StatusTarefa.FINALIZADA, null,
                null, false, null, false, null, false, null, false, null, null
        );
    }

    void processarInstalacaoDeletada(JsonNode raiz) {
        Optional<GithubInstalacao> instalacao = resolverInstalacao(raiz);
        if (instalacao.isEmpty()) {
            return;
        }
        UUID usuarioId = instalacao.get().getUsuarioId();
        projetoRepository.desligarReposGithub(usuarioId, clock.instant());
        sugestaoRepository.deleteByUsuarioIdAndStatus(usuarioId, StatusGithubSugestao.PENDENTE);
        instalacaoRepository.delete(instalacao.get());
    }

    void processarReposRemovidos(JsonNode raiz) {
        Optional<GithubInstalacao> instalacao = resolverInstalacao(raiz);
        if (instalacao.isEmpty()) {
            return;
        }
        List<Long> repoIds = lerIdsReposRemovidos(raiz);
        if (repoIds.isEmpty()) {
            return;
        }
        UUID usuarioId = instalacao.get().getUsuarioId();
        List<Projeto> projetos = projetoRepository.findByUsuarioIdAndGithubRepoIdIn(usuarioId, repoIds);
        if (!projetos.isEmpty()) {
            List<UUID> projetoIds = projetos.stream().map(Projeto::getId).toList();
            sugestaoRepository.deleteByUsuarioIdAndStatusAndProjetoIdIn(
                    usuarioId, StatusGithubSugestao.PENDENTE, projetoIds);
        }
        projetoRepository.desligarReposGithubPorIds(usuarioId, repoIds, clock.instant());
    }

    private static boolean autorConfiavel(JsonNode issue) {
        String associacao = texto(issue.get("author_association"));
        return associacao != null && AUTORES_CONFIAVEIS.contains(associacao);
    }

    private boolean foiCriadaPeloNossoApp(JsonNode issue) {
        JsonNode viaApp = issue.get("performed_via_github_app");
        if (viaApp == null || viaApp.isNull() || !viaApp.isObject()) {
            return false;
        }
        Long appIdPayload = longo(viaApp.get("id"));
        if (appIdPayload == null) {
            return false;
        }
        String appIdConfig = properties.appId();
        if (appIdConfig == null || appIdConfig.isBlank()) {
            return false;
        }
        try {
            return Long.parseLong(appIdConfig.trim()) == appIdPayload;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private Optional<GithubInstalacao> resolverInstalacao(JsonNode raiz) {
        JsonNode installation = raiz.get("installation");
        if (installation == null || !installation.isObject()) {
            return Optional.empty();
        }
        Long installationId = longo(installation.get("id"));
        if (installationId == null) {
            return Optional.empty();
        }
        return instalacaoRepository.findByInstallationId(installationId);
    }

    private void sincronizarNomeRepo(Projeto projeto, @Nullable String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return;
        }
        String normalizado = fullName.trim().toLowerCase(Locale.ROOT);
        if (Objects.equals(normalizado, projeto.getGithubRepo())) {
            return;
        }
        Long repoId = projeto.getGithubRepoId();
        if (repoId == null) {
            return;
        }
        projeto.ligarRepoGithub(repoId, normalizado, clock.instant());
        projetoRepository.save(projeto);
    }

    private boolean tarefaJaLigada(UUID usuarioId, long issueId, String repo, int numero) {
        return tarefaRepository.existsByUsuarioIdAndGithubIssueId(usuarioId, issueId)
                || tarefaRepository.existsByUsuarioIdAndGithubRepoAndGithubIssueNumero(usuarioId, repo, numero);
    }

    private static List<Long> lerIdsReposRemovidos(JsonNode raiz) {
        JsonNode lista = raiz.get("repositories_removed");
        if (lista == null || !lista.isArray()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : lista) {
            Long id = longo(item.get("id"));
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    static String truncar(String valor, int max) {
        if (valor.length() <= max) {
            return valor;
        }
        return valor.substring(0, max);
    }

    private static @Nullable String texto(@Nullable JsonNode node) {
        if (node == null || node.isNull() || !node.isValueNode()) {
            return null;
        }
        String texto = node.asString();
        return texto == null || texto.isBlank() ? null : texto;
    }

    private static String textoOuVazio(@Nullable JsonNode node) {
        if (node == null || node.isNull()) {
            return "";
        }
        if (!node.isValueNode()) {
            return "";
        }
        String texto = node.asString();
        return texto == null ? "" : texto;
    }

    private static @Nullable Long longo(@Nullable JsonNode node) {
        if (node == null || node.isNull() || !node.isIntegralNumber() || !node.canConvertToLong()) {
            return null;
        }
        return node.longValue();
    }

    private static @Nullable Integer inteiro(@Nullable JsonNode node) {
        if (node == null || node.isNull() || !node.isIntegralNumber() || !node.canConvertToInt()) {
            return null;
        }
        return node.intValue();
    }
}
