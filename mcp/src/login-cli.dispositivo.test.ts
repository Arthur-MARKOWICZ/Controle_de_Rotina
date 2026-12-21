import { existsSync, mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError, ControleRotinaApiClient } from "./api-client.js";
import { montarRotulo, runLoginCli } from "./login-cli.js";

const API_URL = "http://localhost:8080";
const CODIGO = { deviceCode: "device-secret", userCode: "WDJB-MJHT", expiraEmSegundos: 600, intervaloSegundos: 5 };

function fakeClient(overrides: Record<string, unknown> = {}): ControleRotinaApiClient {
  return {
    login: vi.fn().mockResolvedValue({ authenticated: true }),
    solicitarCodigoDispositivo: vi.fn().mockResolvedValue(CODIGO),
    consultarTokenDispositivo: vi.fn().mockResolvedValue({ status: "aprovado" }),
    ...overrides,
  } as unknown as ControleRotinaApiClient;
}

describe("montarRotulo", () => {
  it("linux + host conhecido", () => {
    expect(montarRotulo({ CONTROLE_ROTINA_MCP_HOST: "Cursor" }, "linux")).toBe("Linux, Cursor");
  });

  it("sem host: só o sistema operacional", () => {
    expect(montarRotulo({}, "linux")).toBe("Linux");
  });

  it("darwin e win32 viram nomes legíveis", () => {
    expect(montarRotulo({}, "darwin")).toBe("macOS");
    expect(montarRotulo({}, "win32")).toBe("Windows");
  });

  it("plataforma desconhecida: usa o identificador", () => {
    expect(montarRotulo({}, "freebsd")).toBe("freebsd");
  });

  it("host em branco é ignorado e o rótulo cabe em 60 caracteres", () => {
    expect(montarRotulo({ CONTROLE_ROTINA_MCP_HOST: "   " }, "linux")).toBe("Linux");
    expect(montarRotulo({ CONTROLE_ROTINA_MCP_HOST: "x".repeat(200) }, "linux").length).toBeLessThanOrEqual(60);
  });
});

describe("runLoginCli (padrão: código)", () => {
  let dir: string | undefined;
  afterEach(() => {
    if (dir) rmSync(dir, { recursive: true, force: true });
    dir = undefined;
  });

  const base = { env: { CONTROLE_ROTINA_API_BASE_URL: API_URL }, sleep: async () => undefined, now: () => 0 };

  it("sem flags: não pede e-mail nem senha, imprime código e URL", async () => {
    const ask = vi.fn();
    const lines: string[] = [];

    const result = await runLoginCli({
      ...base,
      args: [],
      ask,
      writeLine: (l) => lines.push(l),
      createClient: () => fakeClient(),
      platform: "linux",
    });

    expect(result).toEqual({ ok: true });
    expect(ask).not.toHaveBeenCalled();
    expect(lines.join("\n")).toContain("WDJB-MJHT");
    expect(lines.join("\n")).toContain(`${API_URL}/mcp/autorizar?codigo=WDJB-MJHT`);
  });

  it("envia o rótulo com o sistema operacional e o host", async () => {
    const client = fakeClient();

    await runLoginCli({
      ...base,
      env: { ...base.env, CONTROLE_ROTINA_MCP_HOST: "Cursor" },
      args: [],
      ask: vi.fn(),
      writeLine: () => undefined,
      createClient: () => client,
      platform: "linux",
    });

    expect(client.solicitarCodigoDispositivo).toHaveBeenCalledWith("Linux, Cursor");
  });

  it("negado: ok false, sem criar o arquivo de sessão", async () => {
    dir = mkdtempSync(join(tmpdir(), "cr-mcp-codigo-"));
    const sessionPath = join(dir, "session.json");
    const fetchImpl = vi
      .fn()
      .mockResolvedValueOnce(new Response(JSON.stringify(CODIGO), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ title: "Autorização negada" }), { status: 403 }));
    const lines: string[] = [];

    const result = await runLoginCli({
      ...base,
      env: { ...base.env, CONTROLE_ROTINA_SESSION_PATH: sessionPath },
      args: [],
      ask: vi.fn(),
      writeLine: (l) => lines.push(l),
      createClient: (config) =>
        new ControleRotinaApiClient({
          apiBaseUrl: config.apiBaseUrl,
          sessionStore: { load: () => null, save: () => { throw new Error("não deve gravar"); }, clear: () => undefined },
          fetchImpl,
        }),
    });

    expect(result.ok).toBe(false);
    expect(lines.join("\n")).toContain("Autorização negada");
    expect(existsSync(sessionPath)).toBe(false);
  });

  it("expirado: ok false com orientação", async () => {
    const client = fakeClient({ consultarTokenDispositivo: vi.fn().mockRejectedValue(new ApiError(410, "{}")) });
    const lines: string[] = [];

    const result = await runLoginCli({ ...base, args: [], ask: vi.fn(), writeLine: (l) => lines.push(l), createClient: () => client });

    expect(result.ok).toBe(false);
    expect(lines.join("\n")).toMatch(/expirou/i);
  });

  it("API fora do ar: ok false e mensagem de conexão", async () => {
    const client = fakeClient({ solicitarCodigoDispositivo: vi.fn().mockRejectedValue(new TypeError("fetch failed")) });
    const lines: string[] = [];

    const result = await runLoginCli({ ...base, args: [], ask: vi.fn(), writeLine: (l) => lines.push(l), createClient: () => client });

    expect(result.ok).toBe(false);
    expect(lines.join("\n")).toMatch(/falha de conexão/i);
  });

  it("lança quando CONTROLE_ROTINA_API_BASE_URL ausente", async () => {
    await expect(
      runLoginCli({ env: {}, args: [], ask: vi.fn(), writeLine: () => undefined }),
    ).rejects.toThrow(/CONTROLE_ROTINA_API_BASE_URL is required/);
  });

  it("não chama login por senha no fluxo padrão", async () => {
    const client = fakeClient();

    await runLoginCli({ ...base, args: [], ask: vi.fn(), writeLine: () => undefined, createClient: () => client });

    expect(client.login).not.toHaveBeenCalled();
  });
});

describe("runLoginCli --senha", () => {
  const base = { env: { CONTROLE_ROTINA_API_BASE_URL: API_URL } };

  it("pede e-mail e senha, grava a sessão e não imprime a senha", async () => {
    const client = fakeClient();
    const lines: string[] = [];

    const result = await runLoginCli({
      ...base,
      args: ["--senha"],
      ask: vi.fn().mockResolvedValueOnce("user@example.com").mockResolvedValueOnce("never-print-this"),
      writeLine: (l) => lines.push(l),
      createClient: () => client,
    });

    expect(result).toEqual({ ok: true });
    expect(client.login).toHaveBeenCalledWith("user@example.com", "never-print-this");
    expect(client.solicitarCodigoDispositivo).not.toHaveBeenCalled();
    expect(lines.join("\n")).not.toContain("never-print-this");
  });

  it("401: imprime 'Falha no login (HTTP 401)' sem e-mail nem senha e falha", async () => {
    const client = fakeClient({ login: vi.fn().mockRejectedValue(new ApiError(401, "{}")) });
    const lines: string[] = [];

    const result = await runLoginCli({
      ...base,
      args: ["--senha"],
      ask: vi.fn().mockResolvedValueOnce("user@example.com").mockResolvedValueOnce("wrong-password"),
      writeLine: (l) => lines.push(l),
      createClient: () => client,
    });

    expect(result.ok).toBe(false);
    expect(lines.join("\n")).toContain("Falha no login (HTTP 401)");
    expect(lines.join("\n")).not.toContain("user@example.com");
    expect(lines.join("\n")).not.toContain("wrong-password");
  });

  it("e-mail vazio: não chama a API", async () => {
    const client = fakeClient();

    const result = await runLoginCli({ ...base, args: ["--senha"], ask: vi.fn().mockResolvedValueOnce("  "), writeLine: () => undefined, createClient: () => client });

    expect(result).toEqual({ ok: false, message: "E-mail obrigatório." });
    expect(client.login).not.toHaveBeenCalled();
  });

  it("senha vazia: não chama a API", async () => {
    const client = fakeClient();

    const result = await runLoginCli({ ...base, args: ["--senha"], ask: vi.fn().mockResolvedValueOnce("a@b.com").mockResolvedValueOnce(""), writeLine: () => undefined, createClient: () => client });

    expect(result).toEqual({ ok: false, message: "Senha obrigatória." });
    expect(client.login).not.toHaveBeenCalled();
  });

  it("API fora do ar: falha com mensagem", async () => {
    const client = fakeClient({ login: vi.fn().mockRejectedValue(new Error("fetch failed")) });

    const result = await runLoginCli({ ...base, args: ["--senha"], ask: vi.fn().mockResolvedValueOnce("a@b.com").mockResolvedValueOnce("pw"), writeLine: () => undefined, createClient: () => client });

    expect(result).toEqual({ ok: false, message: "Falha no login: fetch failed" });
  });

  it("flag desconhecida não ativa o modo senha", async () => {
    const client = fakeClient();

    await runLoginCli({ ...base, args: ["--outra"], ask: vi.fn(), writeLine: () => undefined, createClient: () => client, sleep: async () => undefined, now: () => 0 });

    expect(client.login).not.toHaveBeenCalled();
  });
});
