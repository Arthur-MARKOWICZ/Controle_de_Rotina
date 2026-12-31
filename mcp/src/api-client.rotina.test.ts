import { describe, expect, it, vi } from "vitest";
import { ApiError, AuthRequiredError, ControleRotinaApiClient } from "./api-client.js";
import { MemorySessionStore } from "./session-store.js";

const BASE = "http://localhost:8080";
const ID = "11111111-1111-1111-1111-111111111111";
const DATA = "2026-12-22";
const LANCAMENTO_ID = "33333333-3333-3333-3333-333333333333";

function jsonResponse(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", ...headers },
  });
}

function clientWithSession(fetchImpl: typeof fetch) {
  const store = new MemorySessionStore({
    accessToken: "secret-token",
    refreshToken: "refresh-secret",
    refreshCookieName: "refresh_token",
    apiBaseUrl: BASE,
  });
  const client = new ControleRotinaApiClient({ apiBaseUrl: BASE, sessionStore: store, fetchImpl });
  return { store, client };
}

type Caso = [
  nome: string,
  chamar: (c: ControleRotinaApiClient) => Promise<unknown>,
  metodo: string,
  caminho: string,
  body?: unknown,
];

const METODOS: Caso[] = [
  ["listHabitos", (c) => c.listHabitos({ status: "ATIVO", page: 0, size: 20 }), "GET", "/habitos?page=0&size=20&status=ATIVO"],
  ["getHabito", (c) => c.getHabito(ID), "GET", `/habitos/${ID}`],
  ["listHabitosDoDia", (c) => c.listHabitosDoDia(DATA), "GET", `/habitos/do-dia?data=${DATA}`],
  ["createHabito", (c) => c.createHabito({ titulo: "Correr", diasSemana: ["TERCA"] }), "POST", "/habitos", { titulo: "Correr", diasSemana: ["TERCA"] }],
  ["updateHabito", (c) => c.updateHabito(ID, { horarioPreferencial: null }), "PATCH", `/habitos/${ID}`, { horarioPreferencial: null }],
  ["pausarHabito", (c) => c.pausarHabito(ID), "POST", `/habitos/${ID}/pausar`],
  ["reativarHabito", (c) => c.reativarHabito(ID), "POST", `/habitos/${ID}/reativar`],
  ["concluirHabito", (c) => c.concluirHabito(ID, { data: DATA, minutos: 25 }), "POST", `/habitos/${ID}/concluir-direto?data=${DATA}`, { minutos: 25 }],
  ["lancarMetricaHabito", (c) => c.lancarMetricaHabito(ID, 2), "POST", `/habitos/${ID}/metrica/lancamentos`, { delta: 2 }],
  ["definirValorMetricaHabito", (c) => c.definirValorMetricaHabito(ID, 0), "PUT", `/habitos/${ID}/metrica/dia`, { valor: 0 }],
  ["historicoHabito", (c) => c.historicoHabito(ID, { dataDe: DATA, dataAte: DATA }), "GET", `/habitos/${ID}/historico?dataDe=${DATA}&dataAte=${DATA}`],
  ["listDecidir", (c) => c.listDecidir({ promovidos: false }), "GET", "/decidir?promovidos=false"],
  ["getDecidir", (c) => c.getDecidir(ID), "GET", `/decidir/${ID}`],
  ["createDecidir", (c) => c.createDecidir({ titulo: "Carro?" }), "POST", "/decidir", { titulo: "Carro?" }],
  ["updateDecidir", (c) => c.updateDecidir(ID, { projetoId: null }), "PATCH", `/decidir/${ID}`, { projetoId: null }],
  ["promoverDecidir", (c) => c.promoverDecidir(ID, { prioridade: "ALTA" }), "POST", `/decidir/${ID}/promover`, { prioridade: "ALTA" }],
  ["listProjetos", (c) => c.listProjetos({ status: "ATIVO" }), "GET", "/projetos?status=ATIVO"],
  ["getProjeto", (c) => c.getProjeto(ID), "GET", `/projetos/${ID}`],
  ["createProjeto", (c) => c.createProjeto({ nome: "Casa" }), "POST", "/projetos", { nome: "Casa" }],
  ["updateProjeto", (c) => c.updateProjeto(ID, { nome: "Casa 2" }), "PATCH", `/projetos/${ID}`, { nome: "Casa 2" }],
  ["arquivarProjeto", (c) => c.arquivarProjeto(ID), "POST", `/projetos/${ID}/arquivar`],
  ["reativarProjeto", (c) => c.reativarProjeto(ID), "POST", `/projetos/${ID}/reativar`],
  ["listObjetivos", (c) => c.listObjetivos({ status: "CONCLUIDO" }), "GET", "/objetivos?status=CONCLUIDO"],
  ["getObjetivo", (c) => c.getObjetivo(ID), "GET", `/objetivos/${ID}`],
  ["createObjetivo", (c) => c.createObjetivo({ titulo: "Maratona" }), "POST", "/objetivos", { titulo: "Maratona" }],
  ["updateObjetivo", (c) => c.updateObjetivo(ID, { prazo: null }), "PATCH", `/objetivos/${ID}`, { prazo: null }],
  ["concluirObjetivo", (c) => c.concluirObjetivo(ID), "POST", `/objetivos/${ID}/concluir`],
  ["arquivarObjetivo", (c) => c.arquivarObjetivo(ID), "POST", `/objetivos/${ID}/arquivar`],
  ["reabrirObjetivo", (c) => c.reabrirObjetivo(ID), "POST", `/objetivos/${ID}/reabrir`],
  ["listObjetivos por ano", (c) => c.listObjetivos({ ano: 2027, semPeriodo: false }), "GET", "/objetivos?ano=2027&semPeriodo=false"],
  ["listItensObjetivo", (c) => c.listItensObjetivo(ID), "GET", `/objetivos/${ID}/itens`],
  ["evolucaoObjetivo", (c) => c.evolucaoObjetivo(ID), "GET", `/objetivos/${ID}/evolucao`],
  ["listLancamentosObjetivo", (c) => c.listLancamentosObjetivo(ID, { page: 1, size: 5 }), "GET", `/objetivos/${ID}/lancamentos?page=1&size=5`],
  ["lancarAvancoObjetivo", (c) => c.lancarAvancoObjetivo(ID, { id: LANCAMENTO_ID, data: DATA, valor: 1 }), "POST", `/objetivos/${ID}/lancamentos`, { id: LANCAMENTO_ID, data: DATA, valor: 1 }],
  ["corrigirLancamentoObjetivo", (c) => c.corrigirLancamentoObjetivo(ID, LANCAMENTO_ID, { valor: 1 }), "PATCH", `/objetivos/${ID}/lancamentos/${LANCAMENTO_ID}`, { valor: 1 }],
  ["listTags", (c) => c.listTags(), "GET", "/tags"],
  ["createTag", (c) => c.createTag({ nome: "foco" }), "POST", "/tags", { nome: "foco" }],
  ["updateTag", (c) => c.updateTag(ID, { nome: "lazer" }), "PATCH", `/tags/${ID}`, { nome: "lazer" }],
];

/** Caminho com a query ordenada: a ordem dos parâmetros não é contrato. */
function normalizar(url: string): string {
  const u = new URL(url, BASE);
  u.searchParams.sort();
  return u.pathname + u.search;
}

describe.each(METODOS)("ControleRotinaApiClient.%s", (nome, chamar, metodo, caminho, body) => {
  // A API responde 201 ao criar o lançamento (200 = já existia).
  const ok = nome === "lancarAvancoObjetivo" ? 201 : 200;

  it("deveChamarARotaComMetodoBodyEBearer", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(jsonResponse({ id: ID }, ok));
    const { client } = clientWithSession(fetchImpl);

    const result = await chamar(client);

    expect(result).toEqual({ id: ID });
    expect(fetchImpl).toHaveBeenCalledTimes(1);
    const [url, init] = fetchImpl.mock.calls[0] as [string, RequestInit];
    expect(normalizar(url)).toBe(normalizar(caminho));
    expect(init.method ?? "GET").toBe(metodo);
    expect(init.body ? JSON.parse(String(init.body)) : undefined).toEqual(body);
    expect(new Headers(init.headers).get("Authorization")).toBe("Bearer secret-token");
  });

  it("deveRenovarASessaoUmaVezERepetirQuando401", async () => {
    const fetchImpl = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse({ title: "Unauthorized" }, 401))
      .mockResolvedValueOnce(
        jsonResponse({ accessToken: "novo" }, 200, { "set-cookie": "refresh_token=r2; Path=/auth" }),
      )
      .mockResolvedValueOnce(jsonResponse({ id: ID }, ok));
    const { client } = clientWithSession(fetchImpl);

    await expect(chamar(client)).resolves.toEqual({ id: ID });
    expect(fetchImpl).toHaveBeenCalledTimes(3);
    expect(fetchImpl.mock.calls[1]?.[0]).toBe(`${BASE}/auth/refresh`);
  });

  it("deveLancarAuthRequiredELimparSessaoQuandoRefreshFalha", async () => {
    const fetchImpl = vi.fn().mockImplementation(async () => jsonResponse({ title: "Unauthorized" }, 401));
    const { client, store } = clientWithSession(fetchImpl);

    await expect(chamar(client)).rejects.toBeInstanceOf(AuthRequiredError);
    expect(store.load()).toBeNull();
  });

  it.each([400, 404, 409, 500])("deveLancarApiErrorComStatus %i", async (status) => {
    const fetchImpl = vi.fn().mockResolvedValue(jsonResponse({ title: "Falhou" }, status));
    const { client } = clientWithSession(fetchImpl);

    const erro = await chamar(client).catch((e: unknown) => e);

    expect(erro).toBeInstanceOf(ApiError);
    expect(erro).toMatchObject({ status, body: JSON.stringify({ title: "Falhou" }) });
    expect(fetchImpl).toHaveBeenCalledTimes(1);
  });

  it("devePropagarOTempoEsgotadoSemRepetirAChamada", async () => {
    const fetchImpl = vi.fn().mockRejectedValue(new DOMException("tempo esgotado", "TimeoutError"));
    const { client, store } = clientWithSession(fetchImpl);

    await expect(chamar(client)).rejects.toMatchObject({ name: "TimeoutError" });
    expect(fetchImpl).toHaveBeenCalledTimes(1);
    expect(store.load()).not.toBeNull();
  });

  it("deveRejeitarQuandoOProxyDevolveHtmlCom200", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(new Response("<!doctype html>", { status: 200 }));
    const { client } = clientWithSession(fetchImpl);

    await expect(chamar(client)).rejects.toBeInstanceOf(SyntaxError);
  });
});

describe("ControleRotinaApiClient consultas opcionais", () => {
  it("deveOmitirDataEBodyAoConcluirHabitoSemOpcoes", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(jsonResponse({ id: ID }));
    const { client } = clientWithSession(fetchImpl);

    await client.concluirHabito(ID, {});

    const [url, init] = fetchImpl.mock.calls[0] as [string, RequestInit];
    expect(url).toBe(`${BASE}/habitos/${ID}/concluir-direto`);
    expect(init.body ? JSON.parse(String(init.body)) : {}).toEqual({});
  });

  it("deveRepetirOParametroTagIdParaCadaTag", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(jsonResponse({ content: [] }));
    const { client } = clientWithSession(fetchImpl);

    await client.listHabitos({ tagId: ["t1", "t2"] });

    const url = new URL(String(fetchImpl.mock.calls[0]?.[0]));
    expect(url.searchParams.getAll("tagId")).toEqual(["t1", "t2"]);
  });

  it("deveDevolverListaVaziaDeTags", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(jsonResponse([]));
    const { client } = clientWithSession(fetchImpl);

    await expect(client.listTags()).resolves.toEqual([]);
  });
});

describe("lancarAvancoObjetivo", () => {
  const corpo = { id: LANCAMENTO_ID, data: DATA, valor: 1 };

  it("deveDevolverOCorpoSemMarcaQuandoCriado201", async () => {
    const { client } = clientWithSession(vi.fn().mockResolvedValue(jsonResponse(corpo, 201)));

    await expect(client.lancarAvancoObjetivo(ID, corpo)).resolves.toEqual(corpo);
  });

  it("deveMarcarJaExistiaQuandoAApiRespondeu200", async () => {
    const { client } = clientWithSession(vi.fn().mockResolvedValue(jsonResponse(corpo, 200)));

    await expect(client.lancarAvancoObjetivo(ID, { ...corpo, valor: 7 })).resolves.toEqual({
      ...corpo,
      jaExistia: true,
    });
  });

  it("deveDesistirEm20sQuandoAApiNaoResponde", async () => {
    const controle = new AbortController();
    const timeout = vi.spyOn(AbortSignal, "timeout").mockReturnValue(controle.signal);
    const fetchImpl = vi.fn(
      (_url: unknown, init?: RequestInit) =>
        new Promise<Response>((_resolve, reject) => {
          init?.signal?.addEventListener("abort", () => reject(new DOMException("esgotado", "TimeoutError")));
          controle.abort();
        }),
    );
    const { client } = clientWithSession(fetchImpl);

    try {
      await expect(client.lancarAvancoObjetivo(ID, corpo)).rejects.toMatchObject({ name: "TimeoutError" });
      expect(timeout).toHaveBeenCalledWith(20_000);
    } finally {
      timeout.mockRestore();
    }
  }, 1_000);
});
