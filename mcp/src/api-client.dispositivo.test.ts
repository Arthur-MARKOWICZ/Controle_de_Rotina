import { describe, expect, it, vi } from "vitest";
import { ApiError, ControleRotinaApiClient } from "./api-client.js";
import { MemorySessionStore } from "./session-store.js";

const CODIGO = {
  deviceCode: "device-secret",
  userCode: "WDJB-MJHT",
  expiraEmSegundos: 600,
  intervaloSegundos: 5,
};

function json(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", ...headers },
  });
}

function setup(fetchImpl: typeof fetch) {
  const store = new MemorySessionStore();
  const client = new ControleRotinaApiClient({
    apiBaseUrl: "http://localhost:8080",
    sessionStore: store,
    fetchImpl,
  });
  return { store, client };
}

describe("ControleRotinaApiClient.solicitarCodigoDispositivo", () => {
  it("2xx: envia POST /auth/dispositivo/codigo com rotulo, sem Authorization", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(json(CODIGO));
    const { client } = setup(fetchImpl);

    const result = await client.solicitarCodigoDispositivo("Linux, Cursor");

    expect(result).toEqual(CODIGO);
    const [url, init] = fetchImpl.mock.calls[0] as [string, RequestInit];
    expect(url).toBe("http://localhost:8080/auth/dispositivo/codigo");
    expect(init.method).toBe("POST");
    expect(JSON.parse(init.body as string)).toEqual({ rotulo: "Linux, Cursor" });
    expect(new Headers(init.headers).get("Authorization")).toBeNull();
  });

  it("2xx: funciona sem rotulo e sem sessão local", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(json(CODIGO));
    const { client, store } = setup(fetchImpl);

    await expect(client.solicitarCodigoDispositivo()).resolves.toEqual(CODIGO);
    expect(store.load()).toBeNull();
  });

  it("400: lança ApiError com status", async () => {
    const { client } = setup(vi.fn().mockResolvedValue(json({ title: "Rótulo inválido" }, 400)));

    await expect(client.solicitarCodigoDispositivo("x".repeat(61))).rejects.toMatchObject({
      status: 400,
    });
  });

  it("429: lança ApiError 429", async () => {
    const { client } = setup(vi.fn().mockResolvedValue(json({ title: "Muitas tentativas" }, 429)));

    await expect(client.solicitarCodigoDispositivo()).rejects.toBeInstanceOf(ApiError);
  });

  it("500: lança ApiError 500", async () => {
    const { client } = setup(vi.fn().mockResolvedValue(json({}, 500)));

    await expect(client.solicitarCodigoDispositivo()).rejects.toMatchObject({ status: 500 });
  });

  it("timeout/rede: propaga o erro do fetch", async () => {
    const { client } = setup(vi.fn().mockRejectedValue(new TypeError("fetch failed")));

    await expect(client.solicitarCodigoDispositivo()).rejects.toThrow("fetch failed");
  });

  it("HTML do proxy: erro sem vazar o corpo", async () => {
    const html = new Response("<!doctype html><html>segredo-do-proxy</html>", {
      status: 200,
      headers: { "Content-Type": "text/html" },
    });
    const { client } = setup(vi.fn().mockResolvedValue(html));

    const erro = await client.solicitarCodigoDispositivo().catch((e: unknown) => e as Error);

    expect(erro).toBeInstanceOf(Error);
    expect((erro as Error).message).not.toContain("segredo-do-proxy");
  });

  it("JSON inválido ou sem deviceCode/userCode: lança erro", async () => {
    const invalido = new Response("não-é-json", { status: 200 });
    await expect(setup(vi.fn().mockResolvedValue(invalido)).client.solicitarCodigoDispositivo()).rejects.toThrow();
    await expect(
      setup(vi.fn().mockResolvedValue(json({ userCode: "WDJB-MJHT" }))).client.solicitarCodigoDispositivo(),
    ).rejects.toThrow();
  });
});

describe("ControleRotinaApiClient.consultarTokenDispositivo", () => {
  it("200: persiste a sessão do cookie e devolve só o status", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(
      json({ accessToken: "novo-access" }, 200, {
        "set-cookie": "refresh_token=novo-refresh; Path=/auth; HttpOnly; SameSite=Lax",
      }),
    );
    const { client, store } = setup(fetchImpl);

    const result = await client.consultarTokenDispositivo("device-secret");

    expect(result).toEqual({ status: "aprovado" });
    expect(JSON.stringify(result)).not.toContain("novo-access");
    expect(store.load()).toEqual({
      accessToken: "novo-access",
      refreshToken: "novo-refresh",
      refreshCookieName: "refresh_token",
      apiBaseUrl: "http://localhost:8080",
    });
    const [url, init] = fetchImpl.mock.calls[0] as [string, RequestInit];
    expect(url).toBe("http://localhost:8080/auth/dispositivo/token");
    expect(JSON.parse(init.body as string)).toEqual({ deviceCode: "device-secret" });
  });

  it("202: devolve pendente e não grava sessão", async () => {
    const { client, store } = setup(vi.fn().mockResolvedValue(new Response(null, { status: 202 })));

    await expect(client.consultarTokenDispositivo("d")).resolves.toEqual({ status: "pendente" });
    expect(store.load()).toBeNull();
  });

  it.each([403, 404, 409, 410, 429, 500])("%i: lança ApiError com o status e não grava sessão", async (status) => {
    const { client, store } = setup(vi.fn().mockResolvedValue(json({ title: "x" }, status)));

    await expect(client.consultarTokenDispositivo("d")).rejects.toMatchObject({ status });
    expect(store.load()).toBeNull();
  });

  it("200 sem cookie de refresh: erro e sessão não gravada", async () => {
    const { client, store } = setup(vi.fn().mockResolvedValue(json({ accessToken: "a" })));

    await expect(client.consultarTokenDispositivo("d")).rejects.toThrow();
    expect(store.load()).toBeNull();
  });

  it("timeout/rede: propaga o erro", async () => {
    const { client } = setup(vi.fn().mockRejectedValue(new TypeError("fetch failed")));

    await expect(client.consultarTokenDispositivo("d")).rejects.toThrow("fetch failed");
  });

  it("HTML do proxy: erro que não contém o corpo e sem sessão", async () => {
    const html = new Response("<!doctype html><html>segredo-do-proxy</html>", { status: 200 });
    const { client, store } = setup(vi.fn().mockResolvedValue(html));

    const erro = await client.consultarTokenDispositivo("d").catch((e: unknown) => e as Error);

    expect((erro as Error).message).not.toContain("segredo-do-proxy");
    expect(store.load()).toBeNull();
  });

  it("JSON inválido no 200: lança erro", async () => {
    const { client } = setup(vi.fn().mockResolvedValue(new Response("nope", { status: 200 })));

    await expect(client.consultarTokenDispositivo("d")).rejects.toThrow();
  });
});
