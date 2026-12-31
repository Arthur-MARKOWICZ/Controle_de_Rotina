import type { components } from "./schema.js";
import { parseRefreshCookie, readSetCookieHeaders } from "./cookies.js";
import type { SessionStore } from "./session-store.js";

type Schemas = components["schemas"];

export type Prioridade = NonNullable<Schemas["CriarTarefaRequest"]["prioridade"]>;

export type StatusTarefa = Schemas["TarefaResponse"]["status"];

export type CreateTarefaInput = Schemas["CriarTarefaRequest"];

/** `projetoId: null` desvincula o projeto; campos ausentes não mudam. */
export type UpdateTarefaInput = Schemas["AtualizarTarefaRequest"];

export type AcoesTarefasLoteInput = Schemas["AcoesTarefasLoteRequest"];

export type CapacidadeOverrideItem = {
  data: string;
  horas: number;
};

type Paginacao = { page?: number; size?: number };

export type ListHabitosQuery = Paginacao & { status?: Schemas["HabitoResponse"]["status"]; tagId?: string[] };
export type ListDecidirQuery = Paginacao & { promovidos?: boolean; tagId?: string[] };
export type ListProjetosQuery = Paginacao & { status?: Schemas["ProjetoResponse"]["status"]; tagId?: string[] };
export type ListObjetivosQuery = Paginacao & {
  status?: Schemas["ObjetivoResponse"]["status"];
  ano?: number;
  semPeriodo?: boolean;
};

export type LoginSuccess = {
  authenticated: true;
};

export type CodigoDispositivo = Schemas["CodigoDispositivoResponse"];

const RESPOSTA_INVALIDA = "Resposta inválida da API";

/** Menor que o tempo de ferramenta dos clientes MCP: o erro (com o lancamentoId) precisa chegar ao agente. */
const TEMPO_LIMITE_LANCAMENTO_MS = 20_000;

/** JSON de objeto ou erro sem corpo (HTML do proxy e afins não vazam na mensagem). */
function parseJsonObject(text: string): Record<string, unknown> {
  try {
    const body: unknown = JSON.parse(text);
    if (typeof body === "object" && body !== null && !Array.isArray(body)) {
      return body as Record<string, unknown>;
    }
  } catch {
    // cai no erro genérico abaixo
  }
  throw new Error(RESPOSTA_INVALIDA);
}

export type ApiClientOptions = {
  apiBaseUrl: string;
  sessionStore: SessionStore;
  fetchImpl?: typeof fetch;
};

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly body: string,
  ) {
    super(`API request failed with status ${status}`);
    this.name = "ApiError";
  }
}

export class AuthRequiredError extends Error {
  constructor(
    message = "Sessão ausente ou expirada. Rode `cd mcp && pnpm auth-login` no terminal.",
  ) {
    super(message);
    this.name = "AuthRequiredError";
  }
}

/** `title` do ProblemDetail que a API manda quando o JWT é válido mas a conta foi excluída. */
export const TITULO_CONTA_EXCLUIDA = "Conta excluída";

/** A conta foi excluída (pelo app). A sessão local do MCP já foi apagada; não há o que renovar. */
export class ContaExcluidaError extends Error {
  constructor(
    message = "A conta deste MCP foi excluída. A sessão local foi apagada; para usar o MCP, entre com outra conta.",
  ) {
    super(message);
    this.name = "ContaExcluidaError";
  }
}

function ehContaExcluida(text: string): boolean {
  try {
    const body: unknown = JSON.parse(text);
    return (
      typeof body === "object" &&
      body !== null &&
      (body as { title?: unknown }).title === TITULO_CONTA_EXCLUIDA
    );
  } catch {
    return false;
  }
}

/**
 * Cliente HTTP mínimo da API do controle de rotina (paths na raiz: /auth, /tarefas, …).
 * Sessão estilo mobile: access + refresh local; refresh em 401.
 * Não registra tokens, cookies, senhas nem corpos.
 */
export class ControleRotinaApiClient {
  private readonly apiBaseUrl: string;
  private readonly sessionStore: SessionStore;
  private readonly fetchImpl: typeof fetch;
  private refreshInFlight: Promise<void> | null = null;

  constructor(options: ApiClientOptions) {
    this.apiBaseUrl = options.apiBaseUrl.replace(/\/+$/, "");
    this.sessionStore = options.sessionStore;
    this.fetchImpl = options.fetchImpl ?? fetch;
  }

  async login(email: string, password: string): Promise<LoginSuccess> {
    const response = await this.rawFetch("/auth/login", {
      method: "POST",
      headers: {
        Accept: "application/json",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ email, password }),
    });
    const text = await response.text();
    if (!response.ok) {
      throw new ApiError(response.status, text);
    }
    const body = text ? (JSON.parse(text) as Record<string, unknown>) : {};
    this.persistSessionFromAuthResponse(response, body);
    return { authenticated: true };
  }

  /** Pede o código de login por dispositivo. Público: não usa nem exige sessão. */
  async solicitarCodigoDispositivo(rotulo?: string): Promise<CodigoDispositivo> {
    const response = await this.rawFetch("/auth/dispositivo/codigo", {
      method: "POST",
      headers: { Accept: "application/json", "Content-Type": "application/json" },
      body: JSON.stringify({ rotulo }),
    });
    const text = await response.text();
    if (!response.ok) {
      throw new ApiError(response.status, text);
    }
    const body = parseJsonObject(text);
    if (
      typeof body.deviceCode !== "string" ||
      typeof body.userCode !== "string" ||
      typeof body.expiraEmSegundos !== "number" ||
      typeof body.intervaloSegundos !== "number"
    ) {
      throw new Error(RESPOSTA_INVALIDA);
    }
    return {
      deviceCode: body.deviceCode,
      userCode: body.userCode,
      expiraEmSegundos: body.expiraEmSegundos,
      intervaloSegundos: body.intervaloSegundos,
    };
  }

  /** 202 = ainda pendente; 200 grava a sessão (access + cookie de refresh) e devolve só o status. */
  async consultarTokenDispositivo(deviceCode: string): Promise<{ status: "pendente" | "aprovado" }> {
    const response = await this.rawFetch("/auth/dispositivo/token", {
      method: "POST",
      headers: { Accept: "application/json", "Content-Type": "application/json" },
      body: JSON.stringify({ deviceCode }),
    });
    const text = await response.text();
    if (response.status === 202) {
      return { status: "pendente" };
    }
    if (!response.ok) {
      throw new ApiError(response.status, text);
    }
    this.persistSessionFromAuthResponse(response, parseJsonObject(text));
    return { status: "aprovado" };
  }

  async logout(): Promise<void> {
    const session = this.sessionStore.load();
    try {
      if (session) {
        try {
          await this.rawFetch("/auth/logout", {
            method: "POST",
            headers: {
              Authorization: `Bearer ${session.accessToken}`,
              Accept: "application/json",
              Cookie: `${session.refreshCookieName}=${session.refreshToken}`,
            },
          });
        } catch {
          // best-effort: limpa sessão local mesmo se a API estiver inacessível
        }
      }
    } finally {
      this.sessionStore.clear();
    }
  }

  authStatus(): { hasSession: boolean } {
    return { hasSession: this.sessionStore.load() !== null };
  }

  /** Retorna somente o e-mail; demais campos de /me são descartados. */
  async getUserEmail(): Promise<{ email: string }> {
    const user = await this.requestJson<{ email?: unknown }>("/me");
    if (typeof user.email !== "string" || user.email.length === 0) {
      throw new Error("API response did not include a usable email");
    }
    return { email: user.email };
  }

  listTarefas(query: {
    status?: StatusTarefa[];
    prioridade?: Prioridade[];
    page?: number;
    size?: number;
  } = {}): Promise<unknown> {
    const params: Record<string, string | undefined> = {
      page: query.page?.toString(),
      size: query.size?.toString(),
    };
    const search = new URLSearchParams();
    for (const [key, value] of Object.entries(params)) {
      if (value !== undefined && value !== "") {
        search.set(key, value);
      }
    }
    for (const status of query.status ?? []) {
      search.append("status", status);
    }
    for (const prioridade of query.prioridade ?? []) {
      search.append("prioridade", prioridade);
    }
    const qs = search.toString();
    return this.requestJson(qs ? `/tarefas?${qs}` : "/tarefas");
  }

  getTarefa(id: string): Promise<unknown> {
    return this.requestJson(`/tarefas/${encodeURIComponent(id)}`);
  }

  createTarefa(body: CreateTarefaInput): Promise<unknown> {
    return this.requestJson("/tarefas", {
      method: "POST",
      body: JSON.stringify(body),
    });
  }

  updateTarefa(id: string, body: UpdateTarefaInput): Promise<unknown> {
    return this.requestJson(`/tarefas/${encodeURIComponent(id)}`, {
      method: "PATCH",
      body: JSON.stringify(body),
    });
  }

  acoesTarefasLote(body: AcoesTarefasLoteInput): Promise<unknown> {
    return this.requestJson("/tarefas/lote", {
      method: "POST",
      body: JSON.stringify(body),
    });
  }

  getCapacidadeResolvida(query: {
    dataDe?: string;
    dataAte?: string;
  } = {}): Promise<unknown> {
    return this.requestJson(
      this.withQuery("/capacidades/resolvida", {
        dataDe: query.dataDe,
        dataAte: query.dataAte,
      }),
    );
  }

  setCapacidadeOverride(itens: CapacidadeOverrideItem[]): Promise<unknown> {
    return this.requestJson("/capacidades/overrides", {
      method: "POST",
      body: JSON.stringify({ itens }),
    });
  }

  getPlano(data: string, versao?: number): Promise<unknown> {
    return this.requestJson(
      this.withQuery("/planos", {
        data,
        versao: versao?.toString(),
      }),
    );
  }

  gerarPlano(data: string): Promise<unknown> {
    return this.requestJson(this.withQuery("/planos/gerar", { data }), {
      method: "POST",
    });
  }

  addBlocoPlano(
    planoId: string,
    body: { tarefaId?: string; habitoId?: string },
  ): Promise<unknown> {
    return this.requestJson(`/planos/${encodeURIComponent(planoId)}/blocos`, {
      method: "POST",
      body: JSON.stringify(body),
    });
  }

  removeBlocoPlano(planoId: string, blocoId: string): Promise<unknown> {
    return this.requestJson(
      `/planos/${encodeURIComponent(planoId)}/blocos/${encodeURIComponent(blocoId)}`,
      { method: "DELETE" },
    );
  }

  aprovarPlano(planoId: string): Promise<unknown> {
    return this.requestJson(`/planos/${encodeURIComponent(planoId)}/aprovar`, {
      method: "POST",
    });
  }

  listExecucoes(data?: string): Promise<unknown> {
    return this.requestJson(this.withQuery("/execucoes", { data }));
  }

  iniciarExecucao(blocoId: string): Promise<unknown> {
    return this.requestJson("/execucoes/iniciar", {
      method: "POST",
      body: JSON.stringify({ blocoId }),
    });
  }

  concluirExecucao(id: string): Promise<unknown> {
    return this.requestJson(`/execucoes/${encodeURIComponent(id)}/concluir`, {
      method: "POST",
    });
  }

  abortarExecucao(id: string): Promise<unknown> {
    return this.requestJson(`/execucoes/${encodeURIComponent(id)}/abortar`, {
      method: "POST",
    });
  }

  historicoDia(data?: string): Promise<unknown> {
    return this.requestJson(this.withQuery("/historico/dia", { data }));
  }

  historicoSemana(semanaInicio?: string): Promise<unknown> {
    return this.requestJson(
      this.withQuery("/historico/semana", { semanaInicio }),
    );
  }

  listHabitos(query: ListHabitosQuery = {}): Promise<unknown> {
    return this.requestJson(this.withQuery("/habitos", query));
  }

  getHabito(id: string): Promise<unknown> {
    return this.requestJson(this.recurso("habitos", id));
  }

  listHabitosDoDia(data?: string): Promise<unknown> {
    return this.requestJson(this.withQuery("/habitos/do-dia", { data }));
  }

  createHabito(body: Schemas["CriarHabitoRequest"]): Promise<unknown> {
    return this.enviar("POST", "/habitos", body);
  }

  updateHabito(id: string, body: Schemas["AtualizarHabitoRequest"]): Promise<unknown> {
    return this.enviar("PATCH", this.recurso("habitos", id), body);
  }

  pausarHabito(id: string): Promise<unknown> {
    return this.enviar("POST", `${this.recurso("habitos", id)}/pausar`);
  }

  reativarHabito(id: string): Promise<unknown> {
    return this.enviar("POST", `${this.recurso("habitos", id)}/reativar`);
  }

  concluirHabito(id: string, opcoes: { data?: string; minutos?: number }): Promise<unknown> {
    const { data, minutos } = opcoes;
    return this.enviar("POST", this.withQuery(`${this.recurso("habitos", id)}/concluir-direto`, { data }), {
      minutos,
    });
  }

  lancarMetricaHabito(id: string, delta: number): Promise<unknown> {
    return this.enviar("POST", `${this.recurso("habitos", id)}/metrica/lancamentos`, { delta });
  }

  definirValorMetricaHabito(id: string, valor: number): Promise<unknown> {
    return this.enviar("PUT", `${this.recurso("habitos", id)}/metrica/dia`, { valor });
  }

  historicoHabito(id: string, periodo: { dataDe?: string; dataAte?: string }): Promise<unknown> {
    return this.requestJson(this.withQuery(`${this.recurso("habitos", id)}/historico`, periodo));
  }

  listDecidir(query: ListDecidirQuery = {}): Promise<unknown> {
    return this.requestJson(this.withQuery("/decidir", query));
  }

  getDecidir(id: string): Promise<unknown> {
    return this.requestJson(this.recurso("decidir", id));
  }

  createDecidir(body: Schemas["CriarDecidirRequest"]): Promise<unknown> {
    return this.enviar("POST", "/decidir", body);
  }

  updateDecidir(id: string, body: Schemas["AtualizarDecidirRequest"]): Promise<unknown> {
    return this.enviar("PATCH", this.recurso("decidir", id), body);
  }

  promoverDecidir(id: string, body: Schemas["PromoverDecidirRequest"]): Promise<unknown> {
    return this.enviar("POST", `${this.recurso("decidir", id)}/promover`, body);
  }

  listProjetos(query: ListProjetosQuery = {}): Promise<unknown> {
    return this.requestJson(this.withQuery("/projetos", query));
  }

  getProjeto(id: string): Promise<unknown> {
    return this.requestJson(this.recurso("projetos", id));
  }

  createProjeto(body: Schemas["CriarProjetoRequest"]): Promise<unknown> {
    return this.enviar("POST", "/projetos", body);
  }

  updateProjeto(
    id: string,
    body: Pick<Schemas["AtualizarProjetoRequest"], "nome" | "descricao" | "tagIds" | "objetivoIds">,
  ): Promise<unknown> {
    return this.enviar("PATCH", this.recurso("projetos", id), body);
  }

  arquivarProjeto(id: string): Promise<unknown> {
    return this.enviar("POST", `${this.recurso("projetos", id)}/arquivar`);
  }

  reativarProjeto(id: string): Promise<unknown> {
    return this.enviar("POST", `${this.recurso("projetos", id)}/reativar`);
  }

  listObjetivos(query: ListObjetivosQuery = {}): Promise<unknown> {
    return this.requestJson(this.withQuery("/objetivos", query));
  }

  getObjetivo(id: string): Promise<unknown> {
    return this.requestJson(this.recurso("objetivos", id));
  }

  createObjetivo(body: Schemas["CriarObjetivoRequest"]): Promise<unknown> {
    return this.enviar("POST", "/objetivos", body);
  }

  updateObjetivo(id: string, body: Schemas["AtualizarObjetivoRequest"]): Promise<unknown> {
    return this.enviar("PATCH", this.recurso("objetivos", id), body);
  }

  concluirObjetivo(id: string): Promise<unknown> {
    return this.enviar("POST", `${this.recurso("objetivos", id)}/concluir`);
  }

  arquivarObjetivo(id: string): Promise<unknown> {
    return this.enviar("POST", `${this.recurso("objetivos", id)}/arquivar`);
  }

  reabrirObjetivo(id: string): Promise<unknown> {
    return this.enviar("POST", `${this.recurso("objetivos", id)}/reabrir`);
  }

  listItensObjetivo(id: string): Promise<unknown> {
    return this.requestJson(`${this.recurso("objetivos", id)}/itens`);
  }

  evolucaoObjetivo(id: string): Promise<unknown> {
    return this.requestJson(`${this.recurso("objetivos", id)}/evolucao`);
  }

  listLancamentosObjetivo(id: string, query: Paginacao = {}): Promise<unknown> {
    return this.requestJson(this.withQuery(`${this.recurso("objetivos", id)}/lancamentos`, query));
  }

  /** 200 = o id já existia e nada foi gravado (201 ao criar): vira `jaExistia` na resposta. */
  async lancarAvancoObjetivo(id: string, body: Schemas["CriarLancamentoRequest"]): Promise<unknown> {
    let status = 0;
    const lancamento = await this.requestJson<object>(
      `${this.recurso("objetivos", id)}/lancamentos`,
      { method: "POST", body: JSON.stringify(body), signal: AbortSignal.timeout(TEMPO_LIMITE_LANCAMENTO_MS) },
      true,
      (recebido) => (status = recebido),
    );
    return status === 200 ? { ...lancamento, jaExistia: true } : lancamento;
  }

  corrigirLancamentoObjetivo(
    id: string,
    lancamentoId: string,
    body: Schemas["AtualizarLancamentoRequest"],
  ): Promise<unknown> {
    const path = `${this.recurso("objetivos", id)}/lancamentos/${encodeURIComponent(lancamentoId)}`;
    return this.enviar("PATCH", path, body);
  }

  listTags(): Promise<unknown> {
    return this.requestJson("/tags");
  }

  createTag(body: Schemas["CriarTagRequest"]): Promise<unknown> {
    return this.enviar("POST", "/tags", body);
  }

  updateTag(id: string, body: Schemas["AtualizarTagRequest"]): Promise<unknown> {
    return this.enviar("PATCH", this.recurso("tags", id), body);
  }

  private recurso(colecao: string, id: string): string {
    return `/${colecao}/${encodeURIComponent(id)}`;
  }

  private enviar(method: "POST" | "PUT" | "PATCH", path: string, body?: object): Promise<unknown> {
    return this.requestJson(path, { method, body: body && JSON.stringify(body) });
  }

  private persistSessionFromAuthResponse(
    response: Response,
    body: Record<string, unknown>,
  ): void {
    if (typeof body.accessToken !== "string" || body.accessToken.length === 0) {
      throw new Error("Resposta de autenticação sem accessToken");
    }
    const cookie = parseRefreshCookie(readSetCookieHeaders(response.headers));
    if (!cookie) {
      throw new Error("Resposta de autenticação sem cookie de refresh");
    }
    this.sessionStore.save({
      accessToken: body.accessToken,
      refreshToken: cookie.value,
      refreshCookieName: cookie.name,
      apiBaseUrl: this.apiBaseUrl,
    });
  }

  private async refreshSession(): Promise<void> {
    if (this.refreshInFlight) {
      await this.refreshInFlight;
      return;
    }
    this.refreshInFlight = this.doRefresh().finally(() => {
      this.refreshInFlight = null;
    });
    await this.refreshInFlight;
  }

  private async doRefresh(): Promise<void> {
    const session = this.sessionStore.load();
    if (!session) {
      throw new AuthRequiredError();
    }
    const response = await this.rawFetch("/auth/refresh", {
      method: "POST",
      headers: {
        Accept: "application/json",
        Cookie: `${session.refreshCookieName}=${session.refreshToken}`,
      },
    });
    const text = await response.text();
    if (!response.ok) {
      this.sessionStore.clear();
      throw new AuthRequiredError();
    }
    const body = text ? (JSON.parse(text) as Record<string, unknown>) : {};
    try {
      this.persistSessionFromAuthResponse(response, body);
    } catch {
      this.sessionStore.clear();
      throw new AuthRequiredError();
    }
  }

  private withQuery(
    path: string,
    params: Record<string, string | number | boolean | string[] | undefined>,
  ): string {
    const search = new URLSearchParams();
    for (const [key, value] of Object.entries(params)) {
      for (const item of Array.isArray(value) ? value : [value]) {
        if (item !== undefined && item !== "") {
          search.append(key, String(item));
        }
      }
    }
    const qs = search.toString();
    return qs ? `${path}?${qs}` : path;
  }

  private async requestJson<T = unknown>(
    path: string,
    init: RequestInit = {},
    allowRefresh = true,
    aoResponder?: (status: number) => void,
  ): Promise<T> {
    const session = this.sessionStore.load();
    if (!session) {
      throw new AuthRequiredError();
    }

    const headers = new Headers(init.headers);
    headers.set("Authorization", `Bearer ${session.accessToken}`);
    headers.set("Accept", "application/json");
    if (init.body !== undefined) {
      headers.set("Content-Type", "application/json");
    }

    const response = await this.rawFetch(path, {
      ...init,
      headers,
    });

    const text = await response.text();
    if (response.status === 401 && ehContaExcluida(text)) {
      this.sessionStore.clear();
      throw new ContaExcluidaError();
    }

    if (response.status === 401 && allowRefresh) {
      await this.refreshSession();
      return this.requestJson(path, init, false, aoResponder);
    }

    if (!response.ok) {
      if (response.status === 401) {
        this.sessionStore.clear();
        throw new AuthRequiredError();
      }
      throw new ApiError(response.status, text);
    }
    aoResponder?.(response.status);
    if (!text) {
      return null as T;
    }
    return JSON.parse(text) as T;
  }

  private rawFetch(path: string, init: RequestInit): Promise<Response> {
    return this.fetchImpl(`${this.apiBaseUrl}${path}`, init);
  }
}
