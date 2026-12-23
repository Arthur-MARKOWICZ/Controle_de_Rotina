import { describe, expect, it, vi } from "vitest";
import type { ControleRotinaApiClient } from "./api-client.js";
import { avisarSemIssue } from "./ferramentas-rotina.js";

const cliente = (getProjeto: () => Promise<unknown>) =>
  ({ getProjeto: vi.fn(getProjeto) }) as unknown as ControleRotinaApiClient;
const comAuto = () => Promise.resolve({ githubCriarIssueAuto: true });

describe("avisarSemIssue", () => {
  it("deveAvisarQuandoProjetoCriaIssueSozinho", async () => {
    const r = await avisarSemIssue(cliente(comAuto), { id: "t", projetoId: "p" });
    expect(r).toMatchObject({ id: "t", aviso: expect.stringContaining("NÃO foi criada") });
  });

  it.each([
    ["semProjeto", { id: "t", projetoId: null }, comAuto],
    ["respostaVazia", null, comAuto],
    ["projetoSemAuto", { projetoId: "p" }, () => Promise.resolve({ githubCriarIssueAuto: false })],
  ])("naoDeveAvisar_%s", async (_nome, criado, projeto) => {
    expect(await avisarSemIssue(cliente(projeto), criado)).toEqual(criado);
  });

  it.each(["404", "500", "rede"])("deveAvisarSemFalharQuandoConsultaDoProjetoDa%s", async (erro) => {
    const r = await avisarSemIssue(cliente(() => Promise.reject(new Error(erro))), { projetoId: "p" });
    expect(r).toHaveProperty("aviso");
  });
});
