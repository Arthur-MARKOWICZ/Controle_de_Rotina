package com.controlerotina.integracao.notion.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.controlerotina.integracao.TokenCifrador;
import com.controlerotina.integracao.notion.NotionProperties;
import com.controlerotina.integracao.notion.client.NotionClient;
import com.controlerotina.integracao.notion.dto.BaseNotionResponse;
import com.controlerotina.integracao.notion.dto.ColunasNotionResponse;
import com.controlerotina.integracao.notion.dto.ColunasNotionResponse.ColunaNotion;
import com.controlerotina.integracao.notion.dto.PedidoImportacaoNotionRequest;
import com.controlerotina.integracao.notion.dto.PreviaNotionResponse;
import com.controlerotina.integracao.notion.dto.ResultadoImportacaoNotionResponse;
import com.controlerotina.integracao.notion.dto.StatusIntegracaoNotionResponse;
import com.controlerotina.integracao.notion.entity.NotionConexao;
import com.controlerotina.integracao.notion.repository.NotionConexaoRepository;
import com.controlerotina.shared.exception.IntegracaoNotionIndisponivelException;
import com.controlerotina.shared.exception.NotionAcessoRevogadoException;
import com.controlerotina.shared.exception.NotionColunaInvalidaException;
import com.controlerotina.planner.service.PropostaGeracaoService;
import com.controlerotina.shared.exception.NotionEmAndamentoException;
import com.controlerotina.shared.exception.NotionNaoConectadoException;
import com.controlerotina.shared.exception.NotionTokenInvalidoException;
import com.controlerotina.tarefa.dto.TarefaResponse;
import com.controlerotina.tarefa.repository.TarefaRepository;
import com.controlerotina.tarefa.service.TarefaAlteradaEvent;
import com.controlerotina.tarefa.service.TarefaService;

/** Conexão, prévia e importação do Notion. As chamadas ao Notion ficam fora de transação. */
@Service
public class IntegracaoNotionService {

    private final NotionConexaoRepository repository;
    private final NotionClient client;
    private final NotionProperties properties;
    private final TokenCifrador cifrador;
    private final TarefaService tarefaService;
    private final TarefaRepository tarefaRepository;
    private final TransactionTemplate transacao;
    private final Clock clock;
    private final PropostaGeracaoService propostaGeracaoService;
    private final ApplicationEventPublisher eventos;
    private final Set<UUID> emAndamento = ConcurrentHashMap.newKeySet();

    public IntegracaoNotionService(
            NotionConexaoRepository repository,
            NotionClient client,
            NotionProperties properties,
            @Qualifier("notionTokenCifrador") TokenCifrador cifrador,
            TarefaService tarefaService,
            TarefaRepository tarefaRepository,
            TransactionTemplate transacao,
            Clock clock,
            PropostaGeracaoService propostaGeracaoService,
            ApplicationEventPublisher eventos
    ) {
        this.repository = repository;
        this.client = client;
        this.properties = properties;
        this.cifrador = cifrador;
        this.tarefaService = tarefaService;
        this.tarefaRepository = tarefaRepository;
        this.transacao = transacao;
        this.clock = clock;
        this.propostaGeracaoService = propostaGeracaoService;
        this.eventos = eventos;
    }

    public StatusIntegracaoNotionResponse status(UUID usuarioId) {
        NotionConexao conexao = repository.findByUsuarioId(usuarioId).orElse(null);
        return new StatusIntegracaoNotionResponse(properties.disponivel(), conexao != null,
                conexao == null ? null : conexao.getCreatedAt());
    }

    /** Só grava um token que o Notion aceitou. */
    public StatusIntegracaoNotionResponse conectar(UUID usuarioId, String token) {
        exigirDisponivel();
        String limpo = token.strip();
        // Quebra de linha ou não-ASCII não viram cabeçalho HTTP: é token colado errado, não Notion fora do ar.
        if (!limpo.matches("[\\x21-\\x7e]+")) {
            throw new NotionTokenInvalidoException();
        }
        client.listarBases(limpo);
        repository.gravar(UUID.randomUUID(), usuarioId, cifrador.cifrar(limpo), clock.instant());
        return status(usuarioId);
    }

    public void desconectar(UUID usuarioId) {
        if (repository.deleteByUsuarioId(usuarioId) == 0) {
            throw new NotionNaoConectadoException();
        }
    }

    public List<BaseNotionResponse> bases(UUID usuarioId) {
        return comAcesso(usuarioId, token -> client.listarBases(token).stream()
                .map(b -> new BaseNotionResponse(b.id(), b.nome()))
                .toList());
    }

    public ColunasNotionResponse colunas(UUID usuarioId, String baseId) {
        List<NotionClient.Coluna> colunas = comAcesso(usuarioId, token -> client.buscarColunas(token, baseId));
        NotionClient.Coluna titulo = titulo(colunas);
        return new ColunasNotionResponse(new ColunaNotion(titulo.id(), titulo.nome()),
                doTipo(colunas, "date"), doTipo(colunas, "number"), doTipo(colunas, "status", "checkbox"));
    }

    public PreviaNotionResponse previa(UUID usuarioId, PedidoImportacaoNotionRequest pedido) {
        return umaPorVez(usuarioId, () -> montarPrevia(usuarioId, pedido));
    }

    private PreviaNotionResponse montarPrevia(UUID usuarioId, PedidoImportacaoNotionRequest pedido) {
        NotionClient.Leitura leitura = ler(usuarioId, pedido);
        NotionPlanejamento.Plano plano = planejar(usuarioId, leitura, pedido);
        return new PreviaNotionResponse(
                plano.novas().stream()
                        .map(l -> new PreviaNotionResponse.LinhaNova(l.titulo(), l.prazo(), l.duracaoMinutos(),
                                l.avisos()))
                        .toList(),
                plano.ignoradas(), plano.restantes(), leitura.parcial());
    }

    /** Tudo ou nada: a unicidade de {@code notion_page_id} desfaz a importação que perder uma corrida. */
    public ResultadoImportacaoNotionResponse importar(UUID usuarioId, PedidoImportacaoNotionRequest pedido) {
        return umaPorVez(usuarioId, () -> gravarImportacao(usuarioId, pedido));
    }

    private ResultadoImportacaoNotionResponse gravarImportacao(UUID usuarioId, PedidoImportacaoNotionRequest pedido) {
        NotionClient.Leitura leitura = ler(usuarioId, pedido);
        return Objects.requireNonNull(transacao.execute(status -> {
            NotionPlanejamento.Plano plano = planejar(usuarioId, leitura, pedido);
            List<Instant> prazos = new ArrayList<>();
            for (NotionPlanejamento.LinhaPlanejada linha : plano.novas()) {
                TarefaResponse criada = tarefaService.criarImportada(usuarioId, linha.titulo(), linha.prazo(),
                        linha.duracaoMinutos());
                tarefaRepository.findById(criada.id()).orElseThrow().vincularPaginaNotion(linha.pageId());
                prazos.add(criada.prazo());
            }
            // Uma vez por importação: cada evento agenda uma sincronização inteira com o Google Calendar.
            if (!prazos.isEmpty()) {
                eventos.publishEvent(new TarefaAlteradaEvent(usuarioId));
            }
            propostaGeracaoService.gerarSeAlgumaNaJanelaAprovada(usuarioId, prazos);
            return new ResultadoImportacaoNotionResponse(plano.novas().size(), plano.ignoradas().size(),
                    plano.restantes(), leitura.parcial());
        }));
    }

    /** Uma prévia ou importação por usuário: cada uma ocupa uma requisição e o limite de chamadas do Notion. */
    // shortcut: trava em memória; vale por instância, trocar por lock no banco se houver mais de uma.
    private <T> T umaPorVez(UUID usuarioId, Supplier<T> acao) {
        if (!emAndamento.add(usuarioId)) {
            throw new NotionEmAndamentoException();
        }
        try {
            return acao.get();
        } finally {
            emAndamento.remove(usuarioId);
        }
    }

    private NotionPlanejamento.Plano planejar(UUID usuarioId, NotionClient.Leitura leitura,
            PedidoImportacaoNotionRequest pedido) {
        Set<String> jaImportadas = tarefaRepository.findNotionPageIds(usuarioId);
        return NotionPlanejamento.planejar(leitura.linhas(), jaImportadas, pedido.unidade(), clock);
    }

    /** Confere as colunas no esquema atual antes de ler as linhas. */
    private NotionClient.Leitura ler(UUID usuarioId, PedidoImportacaoNotionRequest pedido) {
        return comAcesso(usuarioId, token -> client.ler(token, pedido.baseId(), colunas -> {
            exigirColuna(colunas, pedido.prazo(), "date");
            exigirColuna(colunas, pedido.estimativa(), "number");
            NotionClient.Coluna conclusao = exigirColuna(colunas, pedido.conclusao(), "status", "checkbox");
            return new NotionClient.ColunasEscolhidas(
                    titulo(colunas).id(), pedido.prazo(), pedido.estimativa(), pedido.conclusao(),
                    conclusao == null ? Set.of() : conclusao.opcoesConcluidas());
        }));
    }

    /** Roda com o token do próprio usuário; a recusa dele depois de gravado é revogação. */
    private <T> T comAcesso(UUID usuarioId, Function<String, T> chamada) {
        NotionConexao conexao = repository.findByUsuarioId(usuarioId).orElseThrow(NotionNaoConectadoException::new);
        exigirDisponivel();
        try {
            return chamada.apply(cifrador.decifrar(conexao.getTokenCifrado()));
        } catch (NotionTokenInvalidoException e) {
            throw new NotionAcessoRevogadoException();
        }
    }

    private void exigirDisponivel() {
        if (!properties.disponivel()) {
            throw new IntegracaoNotionIndisponivelException();
        }
    }

    private static NotionClient.Coluna titulo(List<NotionClient.Coluna> colunas) {
        return colunas.stream().filter(c -> c.tipo().equals("title")).findFirst()
                .orElseThrow(NotionColunaInvalidaException::new);
    }

    private static List<ColunaNotion> doTipo(List<NotionClient.Coluna> colunas, String... tipos) {
        Set<String> aceitos = Set.of(tipos);
        return colunas.stream()
                .filter(c -> aceitos.contains(c.tipo()))
                .map(c -> new ColunaNotion(c.id(), c.nome()))
                .toList();
    }

    private static NotionClient.@Nullable Coluna exigirColuna(List<NotionClient.Coluna> colunas,
            @Nullable String id, String... tipos) {
        if (id == null) {
            return null;
        }
        Set<String> aceitos = Set.of(tipos);
        return colunas.stream()
                .filter(c -> c.id().equals(id) && aceitos.contains(c.tipo()))
                .findFirst()
                .orElseThrow(NotionColunaInvalidaException::new);
    }
}
