#!/usr/bin/env node
import { platform as osPlatform } from "node:os";
import { resolve } from "node:path";
import { stdout as output } from "node:process";
import { fileURLToPath } from "node:url";
import { ControleRotinaApiClient } from "./api-client.js";
import { loadConfig, type McpConfig } from "./config.js";
import { type AskFn, type LoginFlowResult, runDeviceLogin, runInteractiveLogin } from "./login-flow.js";
import { FileSessionStore } from "./session-store.js";
import { askVisible, readSecretWithBash } from "./terminal-prompt.js";

export type LoginCliDeps = {
  env?: NodeJS.ProcessEnv;
  ask: AskFn;
  writeLine: (line: string) => void;
  createClient?: (config: McpConfig) => ControleRotinaApiClient;
  /** `--senha` ativa o login por e-mail e senha no terminal; sem flags, usa o código aprovado no app. */
  args?: string[];
  sleep?: (ms: number) => Promise<void>;
  now?: () => number;
  platform?: string;
};

const NOMES_SO: Record<string, string> = { linux: "Linux", darwin: "macOS", win32: "Windows" };
const ROTULO_MAX = 60;

/** "Linux, Cursor": sistema operacional e, se informado, o host MCP (CONTROLE_ROTINA_MCP_HOST). */
export function montarRotulo(env: NodeJS.ProcessEnv, platform: string): string {
  const so = NOMES_SO[platform] ?? platform;
  const host = env.CONTROLE_ROTINA_MCP_HOST?.trim();
  return (host ? `${so}, ${host}` : so).slice(0, ROTULO_MAX);
}

export function createAsk(
  readSecret: (prompt: string) => string = readSecretWithBash,
  readVisible: (prompt: string) => Promise<string> = askVisible,
): AskFn {
  return async (prompt, options) =>
    options?.secret ? readSecret(prompt) : readVisible(prompt);
}

export function formatLoginCliCrash(error: unknown): string {
  return error instanceof Error ? error.message : "login-cli failed";
}

export async function runLoginCli(deps: LoginCliDeps): Promise<LoginFlowResult> {
  const config = loadConfig(deps.env);
  deps.writeLine(`API: ${config.apiBaseUrl}`);
  deps.writeLine(`Sessão: ${config.sessionPath}`);
  const client =
    deps.createClient?.(config) ??
    new ControleRotinaApiClient({
      apiBaseUrl: config.apiBaseUrl,
      sessionStore: new FileSessionStore(config.sessionPath),
    });
  if (!(deps.args ?? []).includes("--senha")) {
    return runDeviceLogin({
      client,
      apiBaseUrl: config.apiBaseUrl,
      rotulo: montarRotulo(deps.env ?? process.env, deps.platform ?? osPlatform()),
      writeLine: deps.writeLine,
      sleep: deps.sleep ?? ((ms) => new Promise((done) => setTimeout(done, ms))),
      now: deps.now ?? Date.now,
    });
  }
  return runInteractiveLogin({
    client,
    ask: deps.ask,
    writeLine: deps.writeLine,
  });
}

async function main(): Promise<void> {
  const result = await runLoginCli({
    args: process.argv.slice(2),
    ask: createAsk(),
    writeLine: (line) => output.write(`${line}\n`),
  });
  process.exitCode = result.ok ? 0 : 1;
}

function isCliEntrypoint(): boolean {
  const entry = process.argv[1];
  if (!entry) {
    return false;
  }
  try {
    return fileURLToPath(import.meta.url) === resolve(entry);
  } catch {
    return false;
  }
}

if (isCliEntrypoint()) {
  main().catch((error: unknown) => {
    console.error(formatLoginCliCrash(error));
    process.exit(1);
  });
}
