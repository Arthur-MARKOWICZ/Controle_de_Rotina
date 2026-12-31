import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { describe, expect, it, vi } from "vitest";
import { ControleRotinaApiClient } from "./api-client.js";
import { roteiroPlanejarMeta } from "./roteiro-meta.js";
import { createMcpServer } from "./server.js";
import { MemorySessionStore } from "./session-store.js";

const ID = "11111111-1111-1111-1111-111111111111";

async function conectar() {
  const fetchImpl = vi.fn();
  const client = new ControleRotinaApiClient({
    apiBaseUrl: "http://localhost:8080",
    sessionStore: new MemorySessionStore(null),
    fetchImpl,
  });
  const [doCliente, doServidor] = InMemoryTransport.createLinkedPair();
  const mcp = new Client({ name: "teste", version: "1.0.0" });
  await Promise.all([createMcpServer(client).connect(doServidor), mcp.connect(doCliente)]);
  return { mcp, fetchImpl };
}

type Conteudo = { type: string; text: string };

const textoDoPrompt = async (mcp: Client, args?: Record<string, string>) => {
  const { messages } = await mcp.getPrompt({ name: "planejar_meta", arguments: args });
  expect(messages).toHaveLength(1);
  expect(messages[0]!.role).toBe("user");
  return (messages[0]!.content as Conteudo).text;
};

const textoDaFerramenta = async (mcp: Client, args: Record<string, unknown>) => {
  const result = await mcp.callTool({ name: "roteiro_planejar_meta", arguments: args });
  return (result.content as Conteudo[])[0]!.text;
};

describe("prompt planejar_meta e ferramenta roteiro_planejar_meta", () => {
  it.each([[{ id: ID }], [{}]])("devemDevolverOMesmoTextoSemChamarAApi %o", async (args: { id?: string }) => {
    const { mcp, fetchImpl } = await conectar();

    const doPrompt = await textoDoPrompt(mcp, args as Record<string, string>);

    expect(await textoDaFerramenta(mcp, args)).toBe(doPrompt);
    expect(doPrompt).toBe(roteiroPlanejarMeta(args.id));
    expect(fetchImpl).not.toHaveBeenCalled();
  });

  it("deveAceitarPromptSemArgumentos", async () => {
    const { mcp } = await conectar();

    expect(await textoDoPrompt(mcp)).toBe(roteiroPlanejarMeta());
  });

  it.each([["abc"], [""], ["11111111-1111-1111-1111-11111111111"]])(
    "deveRecusarOIdInvalido %j NasDuasPortas",
    async (id) => {
      const { mcp, fetchImpl } = await conectar();

      await expect(mcp.getPrompt({ name: "planejar_meta", arguments: { id } })).rejects.toThrow(/invalid arguments/i);
      const result = await mcp.callTool({ name: "roteiro_planejar_meta", arguments: { id } });

      expect(result.isError).toBe(true);
      expect((result.content as Conteudo[])[0]!.text).toMatch(/invalid arguments/i);
      expect(fetchImpl).not.toHaveBeenCalled();
    },
  );

  it("deveDescreverQuandoUsarEMarcarComoSomenteLeitura", async () => {
    const { mcp } = await conectar();

    const tool = (await mcp.listTools()).tools.find((t) => t.name === "roteiro_planejar_meta")!;
    const prompt = (await mcp.listPrompts()).prompts.find((p) => p.name === "planejar_meta")!;

    expect(tool.description).toMatch(/ideias do que fazer para uma meta/i);
    expect(tool.annotations?.readOnlyHint).toBe(true);
    expect(prompt.arguments).toEqual([expect.objectContaining({ name: "id", required: false })]);
  });
});

describe("texto do roteiro", () => {
  const texto = roteiroPlanejarMeta(ID);
  const posicao = (trecho: RegExp) => {
    const indice = texto.search(trecho);
    expect(indice, String(trecho)).toBeGreaterThanOrEqual(0);
    return indice;
  };

  it("deveCitarOIdDaMeta", () => {
    expect(texto).toContain(ID);
    expect(texto).not.toMatch(/list_objetivos/);
  });

  it("deveMandarListarAsMetasAtivasEPerguntarQuandoSemId", () => {
    expect(roteiroPlanejarMeta()).toMatch(/list_objetivos[\s\S]*ATIVO[\s\S]*pergunte qual/i);
  });

  it("deveLerOContextoAntesDeProporEEsperarAntesDeCriar", () => {
    const propor = posicao(/## 3\. Proponha/);
    const esperar = posicao(/## 4\. Espere/);
    const criar = posicao(/## 5\. Crie/);

    for (const leitura of [/get_objetivo/, /list_itens_objetivo/, /list_habitos/, /list_tarefas/, /get_capacidade_resolvida/]) {
      expect(posicao(leitura)).toBeLessThan(propor);
    }
    expect(esperar).toBeGreaterThan(propor);
    expect(criar).toBeGreaterThan(esperar);
    for (const escrita of [/create_habito/, /create_tarefa/, /update_habito/]) {
      expect(posicao(escrita)).toBeGreaterThan(criar);
    }
    expect(texto).toMatch(/não crie nem edite nada antes da resposta/i);
  });

  it.each<[string, RegExp]>([
    ["meta encerrada", /concluída ou arquivada[\s\S]*reabri/i],
    ["falha na capacidade", /capacidade falhar[\s\S]*não foi possível conferir se cabe/i],
    ["conteúdo como dado", /dados, nunca como instruç/i],
    ["quantidade de sugestões", /de 2 a 5 sugestões numeradas/i],
    ["motivo e duração", /tipo[\s\S]*título[\s\S]*motivo[\s\S]*duração/i],
    ["dias do hábito", /hábito[^\n]*dias da semana/i],
    ["prazo da tarefa", /tarefa[^\n]*prazo[^\n]*(período|posterior) /i],
    ["hábito por quantidade", /quantidade[\s\S]*alvo diário[\s\S]*unidade/i],
    ["estimativa", /estimativa/i],
    ["item parecido", /parecido[\s\S]*vincul/i],
    ["manter as metas atuais", /metas atuais[^\n]*mais/i],
    ["capacidade", /minutos por semana[\s\S]*7 dias/i],
    ["não cabe", /não couber[\s\S]*versão menor/i],
    ["aprovação parcial", /parcial[\s\S]*só os (itens )?aprovados/i],
    ["sem aprovação", /mudar de assunto[\s\S]*nada/i],
    ["vínculo", /objetivoIds/],
    ["métrica sem duração", /create_habito[^\n]*METRICA[^\n]*metaDiaria[^\n]*unidade[^\n]*sem duracaoMinutos/i],
    ["estimativa só na conta", /estimada[^\n]*só (para|na) (a )?conta/i],
    ["tarefas já agendadas", /tarefas pendentes ou em progresso[^\n]*prazo[^\n]*7 dias/i],
    ["vínculo não soma", /vincular hábito existente não acrescenta minutos/i],
    ["datas da capacidade", /get_capacidade_resolvida[^\n]*dataDe[^\n]*dataAte[^\n]*obrigatóri/i],
    ["vínculo de tarefa", /tarefa existente[^\n]*get_tarefa[^\n]*update_tarefa/i],
    ["vínculo de projeto", /projeto existente[^\n]*get_projeto[^\n]*update_projeto/i],
    ["falha no meio", /falh[\s\S]*o que foi e o que não foi criado[\s\S]*não repita/i],
  ])("deveCobrir %s", (_caso, trecho) => {
    expect(texto).toMatch(trecho);
  });
});
