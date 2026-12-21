import { describe, expect, it, vi } from "vitest";
import { ApiError, type ControleRotinaApiClient } from "./api-client.js";
import { runDeviceLogin } from "./login-flow.js";

const CODIGO = {
  deviceCode: "device-secret",
  userCode: "WDJB-MJHT",
  expiraEmSegundos: 600,
  intervaloSegundos: 5,
};

type Resp = { status: "pendente" | "aprovado" } | Error;

function setup(respostas: Resp[], opcoes: { codigo?: typeof CODIGO | Error; relogio?: () => number } = {}) {
  const fila = [...respostas];
  const client = {
    solicitarCodigoDispositivo: vi.fn().mockImplementation(async () => {
      if (opcoes.codigo instanceof Error) throw opcoes.codigo;
      return opcoes.codigo ?? CODIGO;
    }),
    consultarTokenDispositivo: vi.fn().mockImplementation(async () => {
      const proxima = fila.shift();
      if (!proxima) throw new Error("fila de respostas esgotada");
      if (proxima instanceof Error) throw proxima;
      return proxima;
    }),
  } as unknown as ControleRotinaApiClient;
  const lines: string[] = [];
  const sleep = vi.fn().mockResolvedValue(undefined);
  const run = () =>
    runDeviceLogin({
      client,
      apiBaseUrl: "http://localhost:8080",
      rotulo: "Linux, Cursor",
      writeLine: (l) => lines.push(l),
      sleep,
      now: opcoes.relogio ?? (() => 0),
    });
  return { client, lines, sleep, run };
}

describe("runDeviceLogin", () => {
  it("aprovado: imprime código e URL, grava sessão e não pede senha", async () => {
    const { client, lines, run } = setup([{ status: "aprovado" }]);

    const result = await run();

    expect(result).toEqual({ ok: true });
    expect(client.solicitarCodigoDispositivo).toHaveBeenCalledWith("Linux, Cursor");
    expect(lines.join("\n")).toContain("WDJB-MJHT");
    expect(lines.join("\n")).toContain("http://localhost:8080/mcp/autorizar?codigo=WDJB-MJHT");
    expect(lines.join("\n")).toMatch(/sessão salva/i);
    expect(lines.join("\n")).not.toContain("device-secret");
  });

  it("aguardando: continua consultando no intervalo da API até aprovar", async () => {
    const { client, sleep, run } = setup([{ status: "pendente" }, { status: "pendente" }, { status: "aprovado" }]);

    const result = await run();

    expect(result).toEqual({ ok: true });
    expect(client.consultarTokenDispositivo).toHaveBeenCalledTimes(3);
    expect(sleep).toHaveBeenCalledTimes(2);
    expect(sleep).toHaveBeenNthCalledWith(1, 5000);
    expect(sleep).toHaveBeenNthCalledWith(2, 5000);
    expect(vi.mocked(client.consultarTokenDispositivo)).toHaveBeenCalledWith("device-secret");
  });

  it("negado (403): imprime 'Autorização negada' e falha", async () => {
    const { lines, run } = setup([new ApiError(403, "{}")]);

    const result = await run();

    expect(result.ok).toBe(false);
    expect(lines.join("\n")).toContain("Autorização negada");
  });

  it("expirado (410): orienta rodar de novo e falha", async () => {
    const { lines, run } = setup([new ApiError(410, "{}")]);

    const result = await run();

    expect(result.ok).toBe(false);
    expect(lines.join("\n")).toMatch(/expirou/i);
    expect(lines.join("\n")).toMatch(/rode .* de novo|novamente/i);
  });

  it("429: espera mais que o intervalo antes de consultar de novo", async () => {
    const { sleep, run } = setup([new ApiError(429, "{}"), { status: "aprovado" }]);

    const result = await run();

    expect(result).toEqual({ ok: true });
    expect(sleep).toHaveBeenCalledTimes(1);
    expect(sleep.mock.calls[0]?.[0]).toBeGreaterThan(5000);
  });

  it("429 repetido: o backoff cresce a cada resposta", async () => {
    const { sleep, run } = setup([new ApiError(429, "{}"), new ApiError(429, "{}"), { status: "aprovado" }]);

    await run();

    expect(sleep.mock.calls[1]?.[0]).toBeGreaterThan(sleep.mock.calls[0]?.[0] as number);
  });

  it("API fora do ar: mensagem de conexão sem corpo e falha", async () => {
    const { lines, run } = setup([new TypeError("fetch failed")]);

    const result = await run();

    expect(result.ok).toBe(false);
    expect(lines.join("\n")).toMatch(/falha de conexão/i);
  });

  it("falha ao pedir o código: não consulta token e falha", async () => {
    const { client, run } = setup([], { codigo: new TypeError("fetch failed") });

    const result = await run();

    expect(result.ok).toBe(false);
    expect(client.consultarTokenDispositivo).not.toHaveBeenCalled();
  });

  it("HTML/JSON inválido do proxy: não imprime o corpo da resposta", async () => {
    const { lines, run } = setup([new Error("Resposta inválida da API")]);

    const result = await run();

    expect(result.ok).toBe(false);
    expect(lines.join("\n")).not.toContain("<html");
  });

  it("desiste ao passar do prazo de 10 min mesmo sem 410 da API", async () => {
    let t = 0;
    const { lines, run } = setup(Array.from({ length: 200 }, () => ({ status: "pendente" as const })), {
      relogio: () => {
        t += 30_000;
        return t;
      },
    });

    const result = await run();

    expect(result.ok).toBe(false);
    expect(lines.join("\n")).toMatch(/expirou/i);
  });

  it("409 (código já usado): falha com mensagem e não loopa", async () => {
    const { client, run } = setup([new ApiError(409, "{}")]);

    const result = await run();

    expect(result.ok).toBe(false);
    expect(client.consultarTokenDispositivo).toHaveBeenCalledTimes(1);
  });

  it.each([0, -3, Number.NaN, 0.2])("intervaloSegundos=%s: espera ao menos 1 s entre consultas", async (intervaloSegundos) => {
    const { sleep, run } = setup([{ status: "pendente" }, { status: "aprovado" }], {
      codigo: { ...CODIGO, intervaloSegundos },
    });

    const result = await run();

    expect(result).toEqual({ ok: true });
    expect(sleep).toHaveBeenCalledTimes(1);
    expect(sleep).toHaveBeenCalledWith(1000);
  });

  it("intervaloSegundos maior que o piso é respeitado", async () => {
    const { sleep, run } = setup([{ status: "pendente" }, { status: "aprovado" }], {
      codigo: { ...CODIGO, intervaloSegundos: 7 },
    });

    await run();

    expect(sleep).toHaveBeenCalledWith(7000);
  });
});
