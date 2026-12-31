import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { describe, expect, it, vi } from "vitest";
import {
  ApiError,
  AuthRequiredError,
  type ControleRotinaApiClient,
} from "./api-client.js";
import { AUTH_REQUIRED_ACTION, createMcpServer, errorResult, MCP_TOOL_NAMES } from "./server.js";
import { MemorySessionStore, type McpSession } from "./session-store.js";

const TAREFA_ID = "11111111-1111-1111-1111-111111111111";
const PLANO_ID = "22222222-2222-2222-2222-222222222222";

const sessao: McpSession = {
  accessToken: "access",
  refreshToken: "refresh",
  refreshCookieName: "refresh_token",
  apiBaseUrl: "http://localhost:8080",
};

function fakeClient(
  overrides: Partial<ControleRotinaApiClient> = {},
): ControleRotinaApiClient {
  return {
    login: vi.fn(),
    logout: vi.fn(),
    authStatus: vi.fn().mockReturnValue({ hasSession: true }),
    getUserEmail: vi.fn(),
    listTarefas: vi.fn(),
    getTarefa: vi.fn(),
    createTarefa: vi.fn(),
    updateTarefa: vi.fn(),
    getCapacidadeResolvida: vi.fn(),
    setCapacidadeOverride: vi.fn(),
    getPlano: vi.fn(),
    gerarPlano: vi.fn(),
    addBlocoPlano: vi.fn(),
    removeBlocoPlano: vi.fn(),
    aprovarPlano: vi.fn(),
    listExecucoes: vi.fn(),
    iniciarExecucao: vi.fn(),
    concluirExecucao: vi.fn(),
    abortarExecucao: vi.fn(),
    historicoDia: vi.fn(),
    historicoSemana: vi.fn(),
    ...overrides,
  } as unknown as ControleRotinaApiClient;
}

type ToolResult = {
  content: { type: string; text: string }[];
  isError?: boolean;
};

function registeredHandler(
  server: ReturnType<typeof createMcpServer>,
  name: string,
): (args: Record<string, unknown>) => Promise<ToolResult> {
  const tools = (
    server as unknown as {
      _registeredTools: Record<
        string,
        { handler: (args: Record<string, unknown>, extra?: unknown) => Promise<ToolResult> }
      >;
    }
  )._registeredTools;
  const tool = tools[name];
  if (!tool) {
    throw new Error(`tool ${name} not registered`);
  }
  return (args) => tool.handler(args, {});
}

function payloadOf(result: ToolResult): Record<string, unknown> {
  return JSON.parse(result.content[0]!.text) as Record<string, unknown>;
}

describe("MCP tool surface", () => {
  it("deveExporSomenteAsToolsPermitidasNesteCorte", () => {
    expect([...MCP_TOOL_NAMES].sort()).toEqual(
      [
        "abortar_execucao",
        "list_itens_objetivo",
        "evolucao_objetivo",
        "list_lancamentos_objetivo",
        "lancar_avanco_objetivo",
        "corrigir_lancamento_objetivo",
        "roteiro_planejar_meta",
        "add_bloco_plano",
        "aprovar_plano",
        "auth_status",
        "concluir_execucao",
        "create_tarefa",
        "gerar_plano",
        "get_capacidade_resolvida",
        "get_plano",
        "get_tarefa",
        "get_user_email",
        "historico_dia",
        "historico_semana",
        "iniciar_execucao",
        "list_execucoes",
        "list_tarefas",
        "login",
        "logout",
        "remove_bloco_plano",
        "set_capacidade_override",
        "update_tarefa",
        "acoes_lote_tarefas",
        "list_habitos",
        "get_habito",
        "list_habitos_do_dia",
        "create_habito",
        "update_habito",
        "pausar_habito",
        "reativar_habito",
        "concluir_habito",
        "lancar_metrica_habito",
        "definir_valor_metrica_habito",
        "historico_habito",
        "list_decidir",
        "get_decidir",
        "create_decidir",
        "update_decidir",
        "promover_decidir",
        "list_projetos",
        "get_projeto",
        "create_projeto",
        "update_projeto",
        "arquivar_projeto",
        "reativar_projeto",
        "list_objetivos",
        "get_objetivo",
        "create_objetivo",
        "update_objetivo",
        "concluir_objetivo",
        "arquivar_objetivo",
        "reabrir_objetivo",
        "list_tags",
        "create_tag",
        "update_tag",
      ].sort(),
    );
  });

  it("naoDeveExporToolsProibidas", () => {
    const forbidden = [
      "verify_mfa",
      "update_user",
      "get_user",
      "delete_tarefa",
      "restore_tarefa",
      "delete_habito",
      "delete_decidir",
      "delete_tag",
      "restore_habito",
      "arquivar_tag",
      "get_calendario",
      "aceitar_proposta",
    ];
    for (const name of forbidden) {
      expect(MCP_TOOL_NAMES).not.toContain(name);
    }
  });
});

describe("errorResult", () => {
  it("deveDevolverAUTH_REQUIREDApontandoParaOCli", () => {
    const result = errorResult(new AuthRequiredError());
    expect(result.isError).toBe(true);
    const payload = JSON.parse(result.content[0]!.text) as {
      code: string;
      action: string;
      message: string;
    };
    expect(payload.code).toBe("AUTH_REQUIRED");
    expect(payload.action).toBe(AUTH_REQUIRED_ACTION);
    expect(payload.action).toMatch(/auth-login/);
    expect(payload.message).toMatch(/auth-login/);
  });

  it("deveDevolverStatusEBodyParseadoDeApiError", () => {
    const result = errorResult(
      new ApiError(400, '{"title":"Bad Request","detail":"campo inválido"}'),
    );
    expect(result.isError).toBe(true);
    const payload = JSON.parse(result.content[0]!.text) as {
      status: number;
      body: { title: string };
    };
    expect(payload.status).toBe(400);
    expect(payload.body.title).toBe("Bad Request");
  });

  it("deveManterBodyComoTextoQuandoJsonDaApiEInvalido", () => {
    const result = errorResult(new ApiError(500, "<html>oops</html>"));
    const payload = JSON.parse(result.content[0]!.text) as {
      status: number;
      body: unknown;
    };
    expect(payload.status).toBe(500);
    expect(payload.body).toBe("<html>oops</html>");
  });

  it("devePropagar401ComTitleDoProblemDetail", () => {
    const result = errorResult(new ApiError(401, '{"title":"Unauthorized"}'));
    const payload = JSON.parse(result.content[0]!.text) as {
      status: number;
      body: { title: string };
    };
    expect(result.isError).toBe(true);
    expect(payload.status).toBe(401);
    expect(payload.body.title).toBe("Unauthorized");
  });

  it("devePropagar404ComTitleDoProblemDetail", () => {
    const result = errorResult(new ApiError(404, '{"title":"Tarefa não encontrada"}'));
    const payload = JSON.parse(result.content[0]!.text) as {
      status: number;
      body: { title: string };
    };
    expect(payload.status).toBe(404);
    expect(payload.body.title).toBe("Tarefa não encontrada");
  });

  it("devePropagar409ComTitleDoProblemDetail", () => {
    const result = errorResult(new ApiError(409, '{"title":"Plano já aprovado"}'));
    const payload = JSON.parse(result.content[0]!.text) as {
      status: number;
      body: { title: string };
    };
    expect(payload.status).toBe(409);
    expect(payload.body.title).toBe("Plano já aprovado");
  });

  it("deveDevolverMensagemDeErrorGenerico", () => {
    const result = errorResult(new Error("ECONNREFUSED"));
    expect(result.isError).toBe(true);
    expect(result.content[0]!.text).toBe("ECONNREFUSED");
  });

  it("deveDevolverUnknownErrorQuandoValorNaoEError", () => {
    const result = errorResult("boom");
    expect(result.isError).toBe(true);
    expect(result.content[0]!.text).toBe("Unknown error");
  });
});

describe("createMcpServer tool errors", () => {
  it("deveDevolverTarefaQuandoGetTarefaOk", async () => {
    const client = fakeClient({
      getTarefa: vi.fn().mockResolvedValue({ id: TAREFA_ID, titulo: "Estudar" }),
    });
    const handler = registeredHandler(createMcpServer(client), "get_tarefa");
    const result = await handler({ id: TAREFA_ID });
    expect(result.isError).toBeUndefined();
    expect(payloadOf(result)).toMatchObject({ id: TAREFA_ID, titulo: "Estudar" });
  });

  it("deveDevolverAuthStatusSemExporTokens", async () => {
    const client = fakeClient({
      authStatus: vi.fn().mockReturnValue({ hasSession: true }),
    });
    const handler = registeredHandler(createMcpServer(client), "auth_status");
    const result = await handler({});
    expect(payloadOf(result)).toEqual({ hasSession: true });
    expect(JSON.stringify(result)).not.toMatch(/access|refresh/i);
  });

  it("deveListarTarefasNoCaminhoFeliz", async () => {
    const client = fakeClient({
      listTarefas: vi.fn().mockResolvedValue({ content: [] }),
    });
    const handler = registeredHandler(createMcpServer(client), "list_tarefas");
    const result = await handler({ status: ["PENDENTE"], page: 0, size: 20 });
    expect(payloadOf(result)).toEqual({ content: [] });
    expect(client.listTarefas).toHaveBeenCalledWith({
      status: ["PENDENTE"],
      prioridade: undefined,
      page: 0,
      size: 20,
    });
  });

  it("deveLogoutComSucesso", async () => {
    const client = fakeClient({
      logout: vi.fn().mockResolvedValue(undefined),
    });
    const handler = registeredHandler(createMcpServer(client), "logout");
    const result = await handler({});
    expect(payloadOf(result)).toEqual({ loggedOut: true });
    expect(client.logout).toHaveBeenCalledOnce();
  });

  it("devePropagarAUTH_REQUIREDQuandoSessaoExpiraNoMeioDoFluxoSemAlterarSessaoLocal", async () => {
    const store = new MemorySessionStore(sessao);
    const client = fakeClient({
      getTarefa: vi.fn().mockRejectedValue(new AuthRequiredError()),
    });
    const handler = registeredHandler(createMcpServer(client), "get_tarefa");

    const result = await handler({ id: TAREFA_ID });

    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toMatchObject({ code: "AUTH_REQUIRED" });
    expect(store.load()).toEqual(sessao);
  });

  it("devePropagar404DaApiComTitleAoBuscarTarefa", async () => {
    const client = fakeClient({
      getTarefa: vi
        .fn()
        .mockRejectedValue(new ApiError(404, '{"title":"Tarefa não encontrada"}')),
    });
    const handler = registeredHandler(createMcpServer(client), "get_tarefa");
    const result = await handler({ id: TAREFA_ID });
    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toEqual({
      status: 404,
      body: { title: "Tarefa não encontrada" },
    });
  });

  it("devePropagar409DaApiComTitleAoAprovarPlano", async () => {
    const client = fakeClient({
      aprovarPlano: vi
        .fn()
        .mockRejectedValue(new ApiError(409, '{"title":"Plano já aprovado"}')),
    });
    const handler = registeredHandler(createMcpServer(client), "aprovar_plano");
    const result = await handler({ planoId: PLANO_ID });
    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toEqual({
      status: 409,
      body: { title: "Plano já aprovado" },
    });
  });

  it("devePropagar409PlanoVazioComDetailAoAprovarPlanoSemBlocos", async () => {
    const problem = {
      title: "Plano vazio",
      detail: "Não há blocos para aprovar. Ajuste a capacidade ou adicione tarefas e gere uma nova versão.",
    };
    const client = fakeClient({
      aprovarPlano: vi.fn().mockRejectedValue(new ApiError(409, JSON.stringify(problem))),
    });
    const handler = registeredHandler(createMcpServer(client), "aprovar_plano");
    const result = await handler({ planoId: PLANO_ID });
    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toEqual({ status: 409, body: problem });
  });

  it("devePropagar401DaApiComTitleNoLogin", async () => {
    const client = fakeClient({
      login: vi.fn().mockRejectedValue(new ApiError(401, '{"title":"Unauthorized"}')),
    });
    const handler = registeredHandler(createMcpServer(client), "login");
    const result = await handler({ email: "user@example.com", password: "secret" });
    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toEqual({
      status: 401,
      body: { title: "Unauthorized" },
    });
    expect(JSON.stringify(result)).not.toContain("secret");
  });
});

describe("tools de tarefa com o contrato OpenAPI", () => {
  const pagina = {
    content: [{ id: TAREFA_ID, titulo: "Estudar" }],
    page: { size: 20, number: 0, totalElements: 1, totalPages: 1 },
  };

  it("deveRepassarPaginaNoFormatoPagedModelAoListar", async () => {
    const client = fakeClient({ listTarefas: vi.fn().mockResolvedValue(pagina) });
    const handler = registeredHandler(createMcpServer(client), "list_tarefas");

    const result = await handler({});

    expect(payloadOf(result)).toEqual(pagina);
    expect(payloadOf(result)).not.toHaveProperty("totalElements");
  });

  it("deveRepassarListaVaziaComTotaisZero", async () => {
    const vazia = { content: [], page: { size: 20, number: 0, totalElements: 0, totalPages: 0 } };
    const client = fakeClient({ listTarefas: vi.fn().mockResolvedValue(vazia) });
    const handler = registeredHandler(createMcpServer(client), "list_tarefas");

    const result = await handler({});

    expect(result.isError).toBeUndefined();
    expect(payloadOf(result)).toEqual(vazia);
  });

  it("deveOmitirPrazoEProjetoNulosAoCriar", async () => {
    const client = fakeClient({ createTarefa: vi.fn().mockResolvedValue({ id: TAREFA_ID }) });
    const handler = registeredHandler(createMcpServer(client), "create_tarefa");

    await handler({ titulo: "Sem prazo", prioridade: "MEDIA", duracaoMinutos: 30, prazo: null, projetoId: null });

    const body = vi.mocked(client.createTarefa).mock.calls[0][0];
    expect(body.prazo).toBeUndefined();
    expect(body.projetoId).toBeUndefined();
    expect(body.titulo).toBe("Sem prazo");
  });

  it("deveRepassarPrazoEProjetoInformadosAoCriar", async () => {
    const client = fakeClient({ createTarefa: vi.fn().mockResolvedValue({ id: TAREFA_ID }) });
    const handler = registeredHandler(createMcpServer(client), "create_tarefa");
    const prazo = "2026-11-20T12:00:00Z";

    await handler({ titulo: "Com prazo", prioridade: "ALTA", duracaoMinutos: 30, prazo, projetoId: PLANO_ID });

    expect(client.createTarefa).toHaveBeenCalledWith(expect.objectContaining({ prazo, projetoId: PLANO_ID }));
  });

  it("deveOmitirPrazoNuloMasManterProjetoNuloAoAtualizar", async () => {
    const client = fakeClient({ updateTarefa: vi.fn().mockResolvedValue({ id: TAREFA_ID }) });
    const handler = registeredHandler(createMcpServer(client), "update_tarefa");

    await handler({ id: TAREFA_ID, prazo: null, projetoId: null });

    const body = vi.mocked(client.updateTarefa).mock.calls[0][1];
    expect(body.prazo).toBeUndefined();
    expect(body.projetoId).toBeNull();
  });

  it("deveRepassarPrazoInformadoAoAtualizar", async () => {
    const client = fakeClient({ updateTarefa: vi.fn().mockResolvedValue({ id: TAREFA_ID }) });
    const handler = registeredHandler(createMcpServer(client), "update_tarefa");
    const prazo = "2026-11-21T12:00:00Z";

    await handler({ id: TAREFA_ID, prazo });

    expect(client.updateTarefa).toHaveBeenCalledWith(TAREFA_ID, expect.objectContaining({ prazo }));
  });

  it("devePropagar409ComTitleAoAtualizarSemPerderOBody", async () => {
    const client = fakeClient({
      updateTarefa: vi.fn().mockRejectedValue(new ApiError(409, JSON.stringify({ title: "Conflito" }))),
    });
    const handler = registeredHandler(createMcpServer(client), "update_tarefa");

    const result = await handler({ id: TAREFA_ID, titulo: "X" });

    expect(result.isError).toBe(true);
    expect(JSON.stringify(payloadOf(result))).toContain("Conflito");
  });

  it("devePropagar400ComTitleAoCriar", async () => {
    const client = fakeClient({
      createTarefa: vi.fn().mockRejectedValue(new ApiError(400, JSON.stringify({ title: "Requisição inválida" }))),
    });
    const handler = registeredHandler(createMcpServer(client), "create_tarefa");

    const result = await handler({ titulo: "X", prioridade: "MEDIA", duracaoMinutos: 30 });

    expect(result.isError).toBe(true);
    expect(JSON.stringify(payloadOf(result))).toContain("Requisição inválida");
  });

  it("devePropagarAUTH_REQUIREDAoListarComSessaoExpirada", async () => {
    const client = fakeClient({ listTarefas: vi.fn().mockRejectedValue(new AuthRequiredError()) });
    const handler = registeredHandler(createMcpServer(client), "list_tarefas");

    const result = await handler({});

    expect(result.isError).toBe(true);
    expect(JSON.stringify(payloadOf(result))).toContain(AUTH_REQUIRED_ACTION);
  });
});

describe("acoes_lote_tarefas", () => {
  it("deveAplicarLotePorIds", async () => {
    const client = fakeClient({
      acoesTarefasLote: vi.fn().mockResolvedValue({
        aplicadas: [{ id: TAREFA_ID, titulo: "Estudar" }],
        falhas: [],
        idsExcluidos: [],
        xpTotal: null,
      }),
    });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    const result = await handler({ acao: "ALTERAR_PRAZO", ids: [TAREFA_ID], prazo: "2030-01-01T12:00:00Z" });
    expect(payloadOf(result).aplicadas).toHaveLength(1);
    expect(client.acoesTarefasLote).toHaveBeenCalledOnce();
  });

  it("deveAplicarLotePorFiltro", async () => {
    const client = fakeClient({
      acoesTarefasLote: vi.fn().mockResolvedValue({ aplicadas: [], falhas: [], idsExcluidos: [], xpTotal: null }),
    });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    await handler({ acao: "CONCLUIR", filtro: { somenteRaizes: true } });
    expect(client.acoesTarefasLote).toHaveBeenCalledWith(
      expect.objectContaining({ acao: "CONCLUIR", filtro: { somenteRaizes: true } }),
    );
  });

  it("deveEncaminharFiltrosDeDataEInclusaoDeDeletadas", async () => {
    const client = fakeClient({
      acoesTarefasLote: vi.fn().mockResolvedValue({ aplicadas: [], falhas: [], idsExcluidos: [], xpTotal: null }),
    });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    const filtro = {
      criadoDe: "2026-01-01T00:00:00Z",
      criadoAte: "2026-01-31T23:59:59Z",
      atualizadoDe: "2026-02-01T00:00:00Z",
      atualizadoAte: "2026-02-28T23:59:59Z",
      incluirDeletadas: true,
    };
    await handler({ acao: "CONCLUIR", filtro });
    expect(client.acoesTarefasLote).toHaveBeenCalledWith(
      expect.objectContaining({ acao: "CONCLUIR", filtro }),
    );
  });

  it("deveDevolverFalhasParciais", async () => {
    const client = fakeClient({
      acoesTarefasLote: vi.fn().mockResolvedValue({
        aplicadas: [],
        falhas: [{ id: TAREFA_ID, titulo: "Estudar", motivo: "Tarefa bloqueada" }],
        idsExcluidos: [],
        xpTotal: 0,
      }),
    });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    const result = await handler({ acao: "CONCLUIR", ids: [TAREFA_ID] });
    expect(payloadOf(result).falhas).toHaveLength(1);
  });

  it("naoDeveChamarApiSemIdsNemFiltro", async () => {
    const client = fakeClient({ acoesTarefasLote: vi.fn() });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    const result = await handler({ acao: "CONCLUIR" });
    expect(result.isError).toBe(true);
    expect(client.acoesTarefasLote).not.toHaveBeenCalled();
  });

  it("naoDeveChamarApiComIdsEFiltroJuntos", async () => {
    const client = fakeClient({ acoesTarefasLote: vi.fn() });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    const result = await handler({ acao: "CONCLUIR", ids: [TAREFA_ID], filtro: {} });
    expect(result.isError).toBe(true);
    expect(client.acoesTarefasLote).not.toHaveBeenCalled();
  });

  it("devePropagarErro400DaApi", async () => {
    const client = fakeClient({
      acoesTarefasLote: vi.fn().mockRejectedValue(new ApiError(400, '{"title":"Lote inválido"}')),
    });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    const result = await handler({ acao: "CONCLUIR", ids: [TAREFA_ID] });
    expect(result.isError).toBe(true);
    expect(JSON.stringify(payloadOf(result))).toContain("Lote inválido");
  });

  it("naoDeveChamarApiComUuidInvalido", async () => {
    const client = fakeClient({ acoesTarefasLote: vi.fn() });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    const result = await handler({ acao: "CONCLUIR", ids: ["nao-e-uuid"] });
    expect(result.isError).toBe(true);
    expect(client.acoesTarefasLote).not.toHaveBeenCalled();
  });

  it("devePropagarAUTH_REQUIREDNoLote", async () => {
    const client = fakeClient({
      acoesTarefasLote: vi.fn().mockRejectedValue(new AuthRequiredError()),
    });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    const result = await handler({ acao: "CONCLUIR", ids: [TAREFA_ID] });
    expect(result.isError).toBe(true);
    expect(JSON.stringify(payloadOf(result))).toContain("AUTH_REQUIRED");
  });

  it("naoDeveAceitarExcluirNemRestaurarNoLote", async () => {
    const client = fakeClient({ acoesTarefasLote: vi.fn() });
    const handler = registeredHandler(createMcpServer(client), "acoes_lote_tarefas");
    const excluir = await handler({ acao: "EXCLUIR", ids: [TAREFA_ID] });
    const restaurar = await handler({ acao: "RESTAURAR", ids: [TAREFA_ID] });
    expect(excluir.isError).toBe(true);
    expect(restaurar.isError).toBe(true);
    expect(client.acoesTarefasLote).not.toHaveBeenCalled();
  });
});

describe("tarefas vinculadas a metas", () => {
  const META = "44444444-4444-4444-4444-444444444444";
  const BASE_CRIAR = { titulo: "Ler", prioridade: "MEDIA", duracaoMinutos: 30 };

  async function chamarPeloProtocolo(client: ControleRotinaApiClient, name: string, args: Record<string, unknown>) {
    const [doCliente, doServidor] = InMemoryTransport.createLinkedPair();
    const mcp = new Client({ name: "teste", version: "1.0.0" });
    await Promise.all([createMcpServer(client).connect(doServidor), mcp.connect(doCliente)]);
    try {
      return (await mcp.callTool({ name, arguments: args })) as ToolResult;
    } finally {
      await mcp.close();
    }
  }

  /** Corpo como vai na rede: JSON.stringify omite os campos undefined. */
  const corpo = (mock: unknown, indice: number) =>
    JSON.parse(JSON.stringify(vi.mocked(mock as (...a: unknown[]) => unknown).mock.calls[0]![indice])) as Record<string, unknown>;

  it("deveCriarJaVinculadaEDevolverAsMetas", async () => {
    const criada = { id: TAREFA_ID, objetivos: [{ id: META }] };
    const client = fakeClient({ createTarefa: vi.fn().mockResolvedValue(criada) });

    const result = await chamarPeloProtocolo(client, "create_tarefa", { ...BASE_CRIAR, objetivoIds: [META] });

    expect(corpo(client.createTarefa, 0)).toEqual({ ...BASE_CRIAR, objetivoIds: [META] });
    expect(payloadOf(result)).toEqual(criada);
  });

  it("naoDeveEnviarObjetivoIdsAoCriarSemOCampo", async () => {
    const client = fakeClient({ createTarefa: vi.fn().mockResolvedValue({ id: TAREFA_ID }) });

    await chamarPeloProtocolo(client, "create_tarefa", BASE_CRIAR);

    expect(corpo(client.createTarefa, 0)).not.toHaveProperty("objetivoIds");
  });

  it("naoDeveEnviarObjetivoIdsAoEditarSemOCampo", async () => {
    const client = fakeClient({ updateTarefa: vi.fn().mockResolvedValue({ id: TAREFA_ID }) });

    await chamarPeloProtocolo(client, "update_tarefa", { id: TAREFA_ID, titulo: "Novo" });

    expect(corpo(client.updateTarefa, 1)).toEqual({ titulo: "Novo" });
  });

  it.each([[[META]], [[]], [null]])("deveEnviarObjetivoIds %j AoEditar", async (objetivoIds) => {
    const client = fakeClient({ updateTarefa: vi.fn().mockResolvedValue({ id: TAREFA_ID }) });

    await chamarPeloProtocolo(client, "update_tarefa", { id: TAREFA_ID, objetivoIds });

    expect(corpo(client.updateTarefa, 1)).toEqual({ objetivoIds });
  });

  it.each<[string, Record<string, unknown>]>([
    ["create_tarefa", { ...BASE_CRIAR, objetivoIds: ["abc"] }],
    ["create_tarefa", { ...BASE_CRIAR, objetivoIds: null }],
    ["update_tarefa", { id: TAREFA_ID, objetivoIds: ["abc"] }],
    ["update_tarefa", { id: TAREFA_ID, objetivoIds: META }],
  ])("naoDeveChamarAApiQuando %s RecebeObjetivoIdsInvalido (%#)", async (tool, args) => {
    const client = fakeClient();

    const result = await chamarPeloProtocolo(client, tool, args);

    expect(result.isError).toBe(true);
    expect(result.content[0]!.text).toMatch(/invalid arguments/i);
    expect(client.createTarefa).not.toHaveBeenCalled();
    expect(client.updateTarefa).not.toHaveBeenCalled();
  });

  it.each([
    ["create_tarefa", "createTarefa", { ...BASE_CRIAR, objetivoIds: [META] }, 409, "Meta não está ativa"],
    ["update_tarefa", "updateTarefa", { id: TAREFA_ID, objetivoIds: [META] }, 400, "Subtarefa não pode ser vinculada a uma meta"],
    ["update_tarefa", "updateTarefa", { id: TAREFA_ID, objetivoIds: [META] }, 404, "Meta não encontrada"],
  ])("deveRepassarOErroDaApiEm %s (%#)", async (tool, metodo, args, status, title) => {
    const client = fakeClient({ [metodo]: vi.fn().mockRejectedValue(new ApiError(status, JSON.stringify({ title }))) });

    const result = await chamarPeloProtocolo(client, tool, args);

    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toEqual({ status, body: { title } });
  });

  it.each(["create_tarefa", "update_tarefa"])("deveExplicarAsRegrasDeVinculoEm %s", (tool) => {
    const registradas = (createMcpServer(fakeClient()) as unknown as {
      _registeredTools: Record<string, { description: string }>;
    })._registeredTools;

    expect(registradas[tool]!.description).toMatch(/objetivoIds.*metas?/);
    if (tool === "update_tarefa") {
      expect(registradas[tool]!.description).toMatch(/omit.*mant.*null.*remov/is);
    }
  });
});
