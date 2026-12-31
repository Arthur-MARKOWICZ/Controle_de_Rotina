import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { describe, expect, it, vi } from "vitest";
import {
  ApiError,
  AuthRequiredError,
  ContaExcluidaError,
  type ControleRotinaApiClient,
} from "./api-client.js";
import { AUTH_REQUIRED_ACTION, createMcpServer } from "./server.js";

const ID = "11111111-1111-1111-1111-111111111111";
const OUTRO_ID = "22222222-2222-2222-2222-222222222222";
const DATA = "2026-12-22";

type Linha = [tool: string, metodo: string, args: Record<string, unknown>, chamada: unknown[]];

const FERRAMENTAS: Linha[] = [
  ["list_habitos", "listHabitos", { status: "ATIVO", page: 0, size: 20 }, [expect.objectContaining({ status: "ATIVO", page: 0, size: 20 })]],
  ["get_habito", "getHabito", { id: ID }, [ID]],
  ["list_habitos_do_dia", "listHabitosDoDia", { data: DATA }, [DATA]],
  ["create_habito", "createHabito", { titulo: "Correr", diasSemana: ["TERCA"], duracaoMinutos: 30 }, [expect.objectContaining({ titulo: "Correr", diasSemana: ["TERCA"], duracaoMinutos: 30 })]],
  ["update_habito", "updateHabito", { id: ID, titulo: "Nadar" }, [ID, expect.objectContaining({ titulo: "Nadar" })]],
  ["pausar_habito", "pausarHabito", { id: ID }, [ID]],
  ["reativar_habito", "reativarHabito", { id: ID }, [ID]],
  ["concluir_habito", "concluirHabito", { id: ID, data: DATA, minutos: 25 }, [ID, { data: DATA, minutos: 25 }]],
  ["lancar_metrica_habito", "lancarMetricaHabito", { id: ID, delta: 2 }, [ID, 2]],
  ["definir_valor_metrica_habito", "definirValorMetricaHabito", { id: ID, valor: 8 }, [ID, 8]],
  ["historico_habito", "historicoHabito", { id: ID, dataDe: DATA, dataAte: DATA }, [ID, { dataDe: DATA, dataAte: DATA }]],
  ["list_decidir", "listDecidir", { promovidos: false }, [expect.objectContaining({ promovidos: false })]],
  ["get_decidir", "getDecidir", { id: ID }, [ID]],
  ["create_decidir", "createDecidir", { titulo: "Trocar de carro?" }, [expect.objectContaining({ titulo: "Trocar de carro?" })]],
  ["update_decidir", "updateDecidir", { id: ID, titulo: "Outro" }, [ID, expect.objectContaining({ titulo: "Outro" })]],
  ["promover_decidir", "promoverDecidir", { id: ID, prioridade: "ALTA", duracaoMinutos: 30 }, [ID, expect.objectContaining({ prioridade: "ALTA", duracaoMinutos: 30 })]],
  ["list_projetos", "listProjetos", { status: "ATIVO" }, [expect.objectContaining({ status: "ATIVO" })]],
  ["get_projeto", "getProjeto", { id: ID }, [ID]],
  ["create_projeto", "createProjeto", { nome: "Casa" }, [expect.objectContaining({ nome: "Casa" })]],
  ["update_projeto", "updateProjeto", { id: ID, nome: "Casa nova" }, [ID, expect.objectContaining({ nome: "Casa nova" })]],
  ["arquivar_projeto", "arquivarProjeto", { id: ID }, [ID]],
  ["reativar_projeto", "reativarProjeto", { id: ID }, [ID]],
  ["list_objetivos", "listObjetivos", { status: "CONCLUIDO" }, [expect.objectContaining({ status: "CONCLUIDO" })]],
  ["get_objetivo", "getObjetivo", { id: ID }, [ID]],
  ["create_objetivo", "createObjetivo", { titulo: "Maratona", prazo: DATA }, [expect.objectContaining({ titulo: "Maratona", prazo: DATA })]],
  ["update_objetivo", "updateObjetivo", { id: ID, titulo: "Meia" }, [ID, expect.objectContaining({ titulo: "Meia" })]],
  ["concluir_objetivo", "concluirObjetivo", { id: ID }, [ID]],
  ["arquivar_objetivo", "arquivarObjetivo", { id: ID }, [ID]],
  ["reabrir_objetivo", "reabrirObjetivo", { id: ID }, [ID]],
  ["list_itens_objetivo", "listItensObjetivo", { id: ID }, [ID]],
  ["evolucao_objetivo", "evolucaoObjetivo", { id: ID }, [ID]],
  ["list_lancamentos_objetivo", "listLancamentosObjetivo", { id: ID, page: 0, size: 10 }, [ID, { page: 0, size: 10 }]],
  ["corrigir_lancamento_objetivo", "corrigirLancamentoObjetivo", { id: ID, lancamentoId: OUTRO_ID, valor: 1 }, [ID, OUTRO_ID, { valor: 1 }]],
  ["list_tags", "listTags", {}, []],
  ["create_tag", "createTag", { nome: "foco", cor: "#ff0000" }, [expect.objectContaining({ nome: "foco", cor: "#ff0000" })]],
  ["update_tag", "updateTag", { id: ID, nome: "lazer" }, [ID, expect.objectContaining({ nome: "lazer" })]],
];

function fakeClient(metodo: string, impl = vi.fn().mockResolvedValue({ id: ID })) {
  const client = { [metodo]: impl } as unknown as ControleRotinaApiClient;
  return { client, impl };
}

type ToolResult = { content: { type: string; text: string }[]; isError?: boolean };

/** Passa pelo protocolo MCP de verdade, para a validação zod do inputSchema valer. */
async function conectar(client: ControleRotinaApiClient) {
  const server = createMcpServer(client);
  const [doCliente, doServidor] = InMemoryTransport.createLinkedPair();
  const mcp = new Client({ name: "teste", version: "1.0.0" });
  await Promise.all([server.connect(doServidor), mcp.connect(doCliente)]);
  return mcp;
}

async function chamar(
  client: ControleRotinaApiClient,
  name: string,
  args: Record<string, unknown>,
): Promise<ToolResult> {
  const mcp = await conectar(client);
  try {
    return (await mcp.callTool({ name, arguments: args })) as ToolResult;
  } catch (error) {
    return { isError: true, content: [{ type: "text", text: String(error) }] };
  } finally {
    await mcp.close();
  }
}

const payloadOf = (result: ToolResult) => JSON.parse(result.content[0]!.text) as unknown;

async function listarFerramentas() {
  const mcp = await conectar({} as ControleRotinaApiClient);
  const { tools } = await mcp.listTools();
  await mcp.close();
  return tools;
}

describe("metas nas descrições, nomes estáveis", () => {
  // Nomes de ferramenta e de campo continuam "objetivo"; o resto do texto fala em meta.
  const semNomesInternos = (texto: string) => texto.replace(/\w*_objetivos?\b|\bobjetivoIds\b/g, "");

  it("descreve create_objetivo como criação de meta", async () => {
    const tools = await listarFerramentas();

    expect(tools.find((t) => t.name === "create_objetivo")?.description).toBe("Cria uma meta.");
  });

  it("nenhuma ferramenta usa \"objetivo\" fora de nomes de campo e ferramenta", async () => {
    const tools = await listarFerramentas();

    const comPalavraAntiga = tools.filter((t) => /objetivo/i.test(semNomesInternos(JSON.stringify(t))));

    expect(comPalavraAntiga.map((t) => t.name)).toEqual([]);
  });

  it("cita meta onde objetivoIds aparece", async () => {
    const tools = await listarFerramentas();
    const comVinculo = tools.filter((t) => "objetivoIds" in (t.inputSchema.properties ?? {}));

    expect(comVinculo.length).toBeGreaterThan(0);
    for (const tool of comVinculo) {
      expect(JSON.stringify(tool), tool.name).toMatch(/\bmetas?\b/i);
    }
  });
});

describe.each(FERRAMENTAS)("tool %s", (tool, metodo, args, chamada) => {
  it("deveChamarOClienteEDevolverARespostaQuandoEntradaValida", async () => {
    const { client, impl } = fakeClient(metodo);

    const result = await chamar(client, tool, args);

    expect(result.isError).toBeFalsy();
    expect(payloadOf(result)).toEqual({ id: ID });
    expect(impl).toHaveBeenCalledTimes(1);
    expect(impl).toHaveBeenCalledWith(...chamada);
  });

  it.each([
    ["listaVazia", []],
    ["respostaSemCorpo", null],
  ])("naoDeveFalharQuandoApiDevolve %s", async (_caso, resposta) => {
    const { client } = fakeClient(metodo, vi.fn().mockResolvedValue(resposta));

    const result = await chamar(client, tool, args);

    expect(result.isError).toBeFalsy();
    expect(payloadOf(result)).toEqual(resposta);
  });

  it("deveDevolverCONTA_EXCLUIDAQuandoAContaNaoExisteMais", async () => {
    const { client } = fakeClient(metodo, vi.fn().mockRejectedValue(new ContaExcluidaError()));

    const result = await chamar(client, tool, args);

    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toMatchObject({ code: "CONTA_EXCLUIDA" });
  });

  it("deveDevolverAUTH_REQUIREDQuandoSessaoExpira", async () => {
    const { client } = fakeClient(metodo, vi.fn().mockRejectedValue(new AuthRequiredError()));

    const result = await chamar(client, tool, args);

    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toMatchObject({ code: "AUTH_REQUIRED", action: AUTH_REQUIRED_ACTION });
  });

  it.each([
    [400, "Requisição inválida"],
    [403, "Agente sem permissão"],
    [404, "Não encontrado"],
    [409, "Conflito"],
    [500, "Erro interno"],
  ])("deveDevolverStatus %i ETitleDaApi", async (status, title) => {
    const { client } = fakeClient(
      metodo,
      vi.fn().mockRejectedValue(new ApiError(status, JSON.stringify({ title }))),
    );

    const result = await chamar(client, tool, args);

    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toEqual({ status, body: { title } });
  });
});

describe.each(FERRAMENTAS.filter(([, , args]) => "id" in args))(
  "tool %s com id inválido",
  (tool, metodo, args) => {
    it.each([["nao-e-uuid"], [""], [undefined]])(
      "naoDeveChamarAApiQuandoIdE %s",
      async (id) => {
        const { client, impl } = fakeClient(metodo);

        const result = await chamar(client, tool, { ...args, id });

        expect(result.isError).toBe(true);
        expect(result.content[0]!.text).toMatch(/invalid arguments/i);
        expect(impl).not.toHaveBeenCalled();
      },
    );
  },
);

describe("validação de entrada das ferramentas de rotina", () => {
  it.each<[string, string, Record<string, unknown>]>([
    ["list_habitos", "listHabitos", { size: 101 }],
    ["list_habitos", "listHabitos", { page: -1 }],
    ["list_habitos_do_dia", "listHabitosDoDia", { data: "22/12/2026" }],
    ["create_habito", "createHabito", { diasSemana: ["TERCA"] }],
    ["create_habito", "createHabito", { titulo: "Correr" }],
    ["create_habito", "createHabito", { titulo: "x".repeat(121), diasSemana: ["TERCA"] }],
    ["update_habito", "updateHabito", { id: ID, titulo: null }],
    ["concluir_habito", "concluirHabito", { id: ID, data: "ontem" }],
    ["concluir_habito", "concluirHabito", { id: ID, minutos: 0 }],
    ["lancar_metrica_habito", "lancarMetricaHabito", { id: ID }],
    ["lancar_metrica_habito", "lancarMetricaHabito", { id: ID, delta: 1.5 }],
    ["definir_valor_metrica_habito", "definirValorMetricaHabito", { id: ID }],
    ["historico_habito", "historicoHabito", { id: ID, dataDe: "2026-12" }],
    ["create_decidir", "createDecidir", {}],
    ["create_decidir", "createDecidir", { titulo: "x".repeat(121) }],
    ["update_decidir", "updateDecidir", { id: ID, projetoId: "abc" }],
    ["promover_decidir", "promoverDecidir", { id: ID, prioridade: "URGENTE" }],
    ["create_projeto", "createProjeto", {}],
    ["create_projeto", "createProjeto", { nome: "x".repeat(81) }],
    ["list_projetos", "listProjetos", { status: "APAGADO" }],
    ["create_objetivo", "createObjetivo", {}],
    ["create_objetivo", "createObjetivo", { titulo: "x".repeat(81) }],
    ["create_objetivo", "createObjetivo", { titulo: "Ok", prazo: "31-12-2026" }],
    ["create_objetivo", "createObjetivo", { titulo: "Ok", inicio: "01/01/2027" }],
    ["create_objetivo", "createObjetivo", { titulo: "Ok", alvo: { valor: 0, unidade: "livros" } }],
    ["create_objetivo", "createObjetivo", { titulo: "Ok", alvo: { valor: 10_000_001, unidade: "livros" } }],
    ["create_objetivo", "createObjetivo", { titulo: "Ok", alvo: { valor: 1.5, unidade: "livros" } }],
    ["create_objetivo", "createObjetivo", { titulo: "Ok", alvo: { valor: 12, unidade: "livros", habitoId: ID } }],
    ["create_objetivo", "createObjetivo", { titulo: "Ok", alvo: { valor: 12 } }],
    ["create_objetivo", "createObjetivo", { titulo: "Ok", alvo: { valor: 12, unidade: "x".repeat(31) } }],
    ["create_objetivo", "createObjetivo", { titulo: "Ok", alvo: null }],
    ["update_objetivo", "updateObjetivo", { id: ID, alvo: { valor: 0, unidade: "livros" } }],
    ["list_objetivos", "listObjetivos", { ano: "2027" }],
    ["corrigir_lancamento_objetivo", "corrigirLancamentoObjetivo", { id: ID, valor: 1 }],
    ["corrigir_lancamento_objetivo", "corrigirLancamentoObjetivo", { id: ID, lancamentoId: "x", valor: 1 }],
    ["corrigir_lancamento_objetivo", "corrigirLancamentoObjetivo", { id: ID, lancamentoId: OUTRO_ID, valor: 0 }],
    ["create_tag", "createTag", {}],
    ["create_tag", "createTag", { nome: "x".repeat(65) }],
  ])("naoDeveChamarAApiQuandoEntradaDe %s forInvalida (%#)", async (tool, metodo, args) => {
    const { client, impl } = fakeClient(metodo);

    const result = await chamar(client, tool, args);

    expect(result.isError).toBe(true);
    expect(result.content[0]!.text).toMatch(/invalid arguments/i);
    expect(impl).not.toHaveBeenCalled();
  });

  it("deveAceitarTituloNoLimiteDe120Caracteres", async () => {
    const { client, impl } = fakeClient("createDecidir");

    await chamar(client, "create_decidir", { titulo: "x".repeat(120) });

    expect(impl).toHaveBeenCalledTimes(1);
  });
});

describe("comportamentos específicos", () => {
  it("deveListarHabitosDeHojeQuandoSemData", async () => {
    const { client, impl } = fakeClient("listHabitosDoDia", vi.fn().mockResolvedValue([]));

    await chamar(client, "list_habitos_do_dia", {});

    expect(impl).toHaveBeenCalledWith(undefined);
  });

  it.each<[string, string, Record<string, unknown>]>([
    ["update_habito", "updateHabito", { horarioPreferencial: null }],
    ["update_decidir", "updateDecidir", { descricao: null, projetoId: null, decidirAte: null }],
    ["update_objetivo", "updateObjetivo", { descricao: "", prazo: null }],
    ["update_objetivo", "updateObjetivo", { inicio: null, alvo: null }],
    ["update_objetivo", "updateObjetivo", { prazo: DATA }],
  ])("deveEnviarNullESemCamposAusentesEm %s", async (tool, metodo, campos) => {
    const { client, impl } = fakeClient(metodo);

    await chamar(client, tool, { id: ID, ...campos });

    expect(JSON.parse(JSON.stringify(impl.mock.calls[0]![1]))).toEqual(campos);
  });

  it("naoDeveRepassarCamposDoGithubEmUpdateProjeto", async () => {
    const { client, impl } = fakeClient("updateProjeto");

    await chamar(client, "update_projeto", {
      id: ID,
      nome: "Casa",
      githubRepoId: null,
      githubCriarTarefaAuto: true,
      githubCriarIssueAuto: true,
      githubCriarIssueAutoAckPublico: true,
    });

    expect(impl).toHaveBeenCalledTimes(1);
    expect(JSON.parse(JSON.stringify(impl.mock.calls[0]![1]))).toEqual({ nome: "Casa" });
  });

  it("naoDeveExporCamposDoGithubNoSchemaDeUpdateProjeto", async () => {
    const tool = (await listarFerramentas()).find((t) => t.name === "update_projeto");

    const campos = Object.keys(tool?.inputSchema.properties ?? {});

    expect(campos).toContain("nome");
    expect(campos.filter((c) => /github/i.test(c))).toEqual([]);
  });

  it("deveAvisarQueRepetirLancamentoSomaDeNovo", async () => {
    const tool = (await listarFerramentas()).find((t) => t.name === "lancar_metrica_habito");

    expect(tool?.description).toMatch(/soma/i);
    expect(tool?.description).toContain("definir_valor_metrica_habito");
  });

  it("deveVincularTarefaAoProjetoEncontradoEmListProjetos", async () => {
    const client = {
      listProjetos: vi.fn().mockResolvedValue({ content: [{ id: OUTRO_ID }] }),
      createTarefa: vi.fn().mockResolvedValue({ id: ID }),
    } as unknown as ControleRotinaApiClient;

    const lista = payloadOf(await chamar(client, "list_projetos", {})) as { content: { id: string }[] };
    await chamar(client, "create_tarefa", {
      titulo: "Pintar",
      prioridade: "MEDIA",
      duracaoMinutos: 30,
      projetoId: lista.content[0]!.id,
    });

    expect(client.createTarefa).toHaveBeenCalledWith(expect.objectContaining({ projetoId: OUTRO_ID }));
  });

  it("deveExporExatamenteAsFerramentasDeclaradas", async () => {
    const nomes = (await listarFerramentas()).map((t) => t.name);

    expect(nomes).toEqual(expect.arrayContaining(FERRAMENTAS.map(([tool]) => tool)));
    expect(nomes.filter((n) => /delete|excluir|remove|restore|restaurar/.test(n))).toEqual([
      "remove_bloco_plano",
    ]);
  });
});

describe("início, alvo e filtros das metas", () => {
  it.each([
    ["unidade", { valor: 12, unidade: "livros" }],
    ["hábito no valor máximo", { valor: 10_000_000, habitoId: OUTRO_ID }],
  ])("deveCriarMetaComInicioEAlvoDe %s", async (_caso, alvo) => {
    const { client, impl } = fakeClient("createObjetivo");

    await chamar(client, "create_objetivo", { titulo: "Ler", inicio: "2027-01-01", prazo: "2027-12-31", alvo });

    expect(impl).toHaveBeenCalledWith({ titulo: "Ler", inicio: "2027-01-01", prazo: "2027-12-31", alvo });
  });

  it.each([[{ ano: 2027 }], [{ semPeriodo: true }]])("deveRepassarOFiltro %o EmListObjetivos", async (filtro) => {
    const { client, impl } = fakeClient("listObjetivos");

    await chamar(client, "list_objetivos", filtro);

    expect(impl).toHaveBeenCalledWith(filtro);
  });
});

describe("lancar_avanco_objetivo", () => {
  const LANCAMENTO = "33333333-3333-3333-3333-333333333333";
  const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
  type Enviado = { id: string; data: string; valor: number };

  const enviado = (impl: ReturnType<typeof vi.fn>, chamada = 0) => impl.mock.calls[chamada]![1] as Enviado;

  async function comRelogio<T>(instante: string, acao: () => Promise<T>): Promise<T> {
    vi.useFakeTimers({ toFake: ["Date"] });
    vi.setSystemTime(new Date(instante));
    try {
      return await acao();
    } finally {
      vi.useRealTimers();
    }
  }

  it("deveGerarOIdEDevolveLoNaResposta", async () => {
    const { client, impl } = fakeClient("lancarAvancoObjetivo", vi.fn().mockResolvedValue({ valor: 1 }));

    const result = await chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 1, data: DATA });

    expect(enviado(impl).id).toMatch(UUID);
    expect(impl).toHaveBeenCalledWith(ID, { id: enviado(impl).id, data: DATA, valor: 1 });
    expect(payloadOf(result)).toEqual({ valor: 1, lancamentoId: enviado(impl).id });
  });

  it("deveUsarOIdInformadoERepetiloNaRetentativa", async () => {
    const { client, impl } = fakeClient("lancarAvancoObjetivo");
    const args = { id: ID, valor: 2, data: DATA, lancamentoId: LANCAMENTO };

    await chamar(client, "lancar_avanco_objetivo", args);
    await chamar(client, "lancar_avanco_objetivo", args);

    expect(enviado(impl, 0).id).toBe(LANCAMENTO);
    expect(enviado(impl, 1).id).toBe(LANCAMENTO);
  });

  it("deveGerarIdsDiferentesParaChamadasDiferentes", async () => {
    const { client, impl } = fakeClient("lancarAvancoObjetivo");

    await chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 1 });
    await chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 1 });

    expect(enviado(impl, 0).id).not.toBe(enviado(impl, 1).id);
  });

  it.each([
    ["2027-03-11T02:30:00Z", "2027-03-10"],
    ["2027-03-11T03:00:00Z", "2027-03-11"],
    ["2027-01-01T02:59:59Z", "2026-12-31"],
  ])("deveUsarODiaDeSaoPauloQuandoSemData %s", async (instante, esperado) => {
    const { client, impl } = fakeClient("lancarAvancoObjetivo");

    await comRelogio(instante, () => chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 1 }));

    expect(enviado(impl).data).toBe(esperado);
  });

  it("deveDevolverOIdUsadoQuandoOTempoEsgota", async () => {
    const { client, impl } = fakeClient(
      "lancarAvancoObjetivo",
      vi.fn().mockRejectedValue(new DOMException("tempo esgotado", "TimeoutError")),
    );

    const result = await chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 1 });

    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toEqual({
      message: "tempo esgotado",
      lancamentoId: enviado(impl).id,
      data: enviado(impl).data,
      orientacao: expect.stringMatching(/mesmo lancamentoId e data.*não duplica/),
    });
  });

  it("deveAvisarQueNadaFoiSomadoQuandoOLancamentoJaExistia", async () => {
    const gravado = { id: LANCAMENTO, data: DATA, valor: 1, jaExistia: true };
    const { client } = fakeClient("lancarAvancoObjetivo", vi.fn().mockResolvedValue(gravado));

    const result = await chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 9, lancamentoId: LANCAMENTO });

    expect(payloadOf(result)).toMatchObject({
      valor: 1,
      data: DATA,
      lancamentoId: LANCAMENTO,
      aviso: expect.stringMatching(/já existia.*nada foi somado.*corrigir_lancamento_objetivo/i),
    });
  });

  it.each<[string, Error]>([
    ["falha de rede", new TypeError("fetch failed")],
    ["5xx", new ApiError(503, "indisponível")],
    ["resposta ilegível", new SyntaxError("Unexpected token <")],
  ])("deveOrientarARetentativaEm %s", async (_caso, erro) => {
    const { client } = fakeClient("lancarAvancoObjetivo", vi.fn().mockRejectedValue(erro));

    const result = await chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 1, data: DATA });

    expect(payloadOf(result)).toMatchObject({ data: DATA, orientacao: expect.stringMatching(/mesmo lancamentoId/) });
  });

  it.each<[string, Error]>([
    ["400", new ApiError(400, "{}")],
    ["404", new ApiError(404, "{}")],
    ["409", new ApiError(409, "{}")],
    ["sessão ausente", new AuthRequiredError()],
    ["conta excluída", new ContaExcluidaError()],
  ])("naoDeveOrientarARetentativaEm %s", async (_caso, erro) => {
    const { client } = fakeClient("lancarAvancoObjetivo", vi.fn().mockRejectedValue(erro));

    const result = await chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 1, data: DATA });

    expect(result.isError).toBe(true);
    expect(payloadOf(result)).not.toHaveProperty("orientacao");
    expect(payloadOf(result)).toHaveProperty("data", DATA);
  });

  it.each([
    [409, "Alvo somado por hábito"],
    [400, "Data de lançamento inválida"],
    [404, "Meta não encontrada"],
    [500, "Erro interno"],
  ])("deveManterStatus %i ETitleEAcrescentarOId", async (status, title) => {
    const { client } = fakeClient(
      "lancarAvancoObjetivo",
      vi.fn().mockRejectedValue(new ApiError(status, JSON.stringify({ title }))),
    );

    const result = await chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 1, lancamentoId: LANCAMENTO });

    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toMatchObject({ status, body: { title }, lancamentoId: LANCAMENTO });
  });

  it.each([
    [new AuthRequiredError(), "AUTH_REQUIRED"],
    [new ContaExcluidaError(), "CONTA_EXCLUIDA"],
  ])("deveManterOCodigoDeSessaoEAcrescentarOId %#", async (erro, code) => {
    const { client } = fakeClient("lancarAvancoObjetivo", vi.fn().mockRejectedValue(erro));

    const result = await chamar(client, "lancar_avanco_objetivo", { id: ID, valor: 1, lancamentoId: LANCAMENTO });

    expect(result.isError).toBe(true);
    expect(payloadOf(result)).toMatchObject({ code, lancamentoId: LANCAMENTO });
  });

  it.each([
    [{ valor: 1 }],
    [{ id: "x", valor: 1 }],
    [{ id: ID }],
    [{ id: ID, valor: 0 }],
    [{ id: ID, valor: 1.5 }],
    [{ id: ID, valor: 10_000_001 }],
    [{ id: ID, valor: 1, data: "ontem" }],
    [{ id: ID, valor: 1, lancamentoId: "abc" }],
  ])("naoDeveChamarAApiQuandoEntradaInvalida %o", async (args) => {
    const { client, impl } = fakeClient("lancarAvancoObjetivo");

    const result = await chamar(client, "lancar_avanco_objetivo", args);

    expect(result.isError).toBe(true);
    expect(result.content[0]!.text).toMatch(/invalid arguments/i);
    expect(impl).not.toHaveBeenCalled();
  });

  it("deveExplicarARetentativaENaoOferecerRemocao", async () => {
    const tools = await listarFerramentas();

    expect(tools.find((t) => t.name === "lancar_avanco_objetivo")?.description).toMatch(/mesmo lancamentoId não duplica/);
    expect(tools.filter((t) => /(remov|delet|exclu).*lancamento/i.test(t.name))).toEqual([]);
  });
});
