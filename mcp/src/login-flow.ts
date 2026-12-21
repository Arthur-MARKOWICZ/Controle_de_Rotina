import { ApiError, type ControleRotinaApiClient } from "./api-client.js";

export type AskFn = (prompt: string, options?: { secret?: boolean }) => Promise<string>;

export type LoginFlowDeps = {
  client: ControleRotinaApiClient;
  ask: AskFn;
  writeLine: (line: string) => void;
};

export type LoginFlowResult =
  | { ok: true }
  | { ok: false; message: string };

/**
 * Fluxo interativo de login para CLI local (sem MFA).
 * Não ecoa senha nem tokens nas mensagens.
 */
export async function runInteractiveLogin(
  deps: LoginFlowDeps,
): Promise<LoginFlowResult> {
  const email = (await deps.ask("E-mail: ")).trim();
  if (!email) {
    const message = "E-mail obrigatório.";
    deps.writeLine(message);
    return { ok: false, message };
  }

  const password = await deps.ask("Senha: ", { secret: true });
  if (!password) {
    const message = "Senha obrigatória.";
    deps.writeLine(message);
    return { ok: false, message };
  }

  try {
    await deps.client.login(email, password);
    deps.writeLine("Sessão salva (access ~15 min). Pode voltar ao chat.");
    return { ok: true };
  } catch (error) {
    const message = formatLoginError(error);
    deps.writeLine(message);
    return { ok: false, message };
  }
}

function formatLoginError(error: unknown): string {
  if (error instanceof ApiError) {
    return `Falha no login (HTTP ${error.status}). Verifique e-mail e senha.`;
  }
  if (error instanceof Error) {
    return `Falha no login: ${error.message}`;
  }
  return "Falha no login.";
}

export type DeviceLoginDeps = {
  client: ControleRotinaApiClient;
  apiBaseUrl: string;
  rotulo: string;
  writeLine: (line: string) => void;
  sleep: (ms: number) => Promise<void>;
  now: () => number;
};

const ESPERA_MAXIMA_MS = 60_000;

/**
 * Login por código de dispositivo: imprime o código, espera a aprovação no app e grava a sessão.
 * Nunca pede senha nem imprime deviceCode, tokens ou corpos de resposta.
 */
export async function runDeviceLogin(deps: DeviceLoginDeps): Promise<LoginFlowResult> {
  const falha = (message: string): LoginFlowResult => {
    deps.writeLine(message);
    return { ok: false, message };
  };

  let codigo: Awaited<ReturnType<ControleRotinaApiClient["solicitarCodigoDispositivo"]>>;
  try {
    codigo = await deps.client.solicitarCodigoDispositivo(deps.rotulo);
  } catch (error) {
    return falha(
      error instanceof ApiError
        ? `Falha ao pedir o código (HTTP ${error.status}).`
        : MENSAGEM_CONEXAO,
    );
  }

  const url = `${deps.apiBaseUrl.replace(/\/+$/, "")}/mcp/autorizar?codigo=${encodeURIComponent(codigo.userCode)}`;
  deps.writeLine(`Código: ${codigo.userCode}`);
  deps.writeLine(`Autorize em: ${url}`);
  deps.writeLine("Aguardando a aprovação no app...");

  // piso de 1 s: a API não pode induzir polling em laço apertado (intervalo 0, negativo ou inválido)
  const intervaloMs = (Number.isFinite(codigo.intervaloSegundos) ? Math.max(codigo.intervaloSegundos, 1) : 1) * 1000;
  const limite = deps.now() + codigo.expiraEmSegundos * 1000;
  let seguidos429 = 0;
  for (;;) {
    if (deps.now() >= limite) {
      return falha(MENSAGEM_EXPIRADO);
    }
    let espera = intervaloMs;
    try {
      const { status } = await deps.client.consultarTokenDispositivo(codigo.deviceCode);
      if (status === "aprovado") {
        deps.writeLine("Sessão salva (access ~15 min, renovada sozinha). Pode voltar ao chat.");
        return { ok: true };
      }
      seguidos429 = 0;
    } catch (error) {
      if (!(error instanceof ApiError)) {
        return falha(MENSAGEM_CONEXAO);
      }
      if (error.status === 429) {
        seguidos429 += 1;
        espera = Math.min(intervaloMs * 2 ** seguidos429, ESPERA_MAXIMA_MS);
      } else if (error.status === 403) {
        return falha("Autorização negada.");
      } else if (error.status === 410) {
        return falha(MENSAGEM_EXPIRADO);
      } else if (error.status === 404 || error.status === 409) {
        return falha("Código inválido ou já utilizado. Rode controle-rotina-login de novo.");
      } else {
        return falha(`Falha ao consultar a autorização (HTTP ${error.status}).`);
      }
    }
    await deps.sleep(espera);
  }
}

const MENSAGEM_EXPIRADO = "O código expirou. Rode controle-rotina-login de novo.";
const MENSAGEM_CONEXAO =
  "Falha de conexão com a API. Confira CONTROLE_ROTINA_API_BASE_URL e tente de novo.";
