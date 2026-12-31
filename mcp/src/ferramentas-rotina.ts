import { z } from "zod";
import type { ControleRotinaApiClient } from "./api-client.js";

export type RegistrarFerramenta = <S extends z.ZodRawShape>(
  name: string,
  title: string,
  description: string,
  inputSchema: S,
  executar: (input: z.output<z.ZodObject<S>>) => Promise<unknown>,
) => void;

// guid: aceita o mesmo que o backend (java.util.UUID); uuid() do zod exige os bits de versão da RFC.
const uuid = z.guid();
const data = z
  .string()
  .regex(/^\d{4}-\d{2}-\d{2}$/, "Use YYYY-MM-DD")
  .describe("Data YYYY-MM-DD");
const instante = z.string().datetime({ offset: true });
const uuids = z.array(uuid);
const prioridade = z.enum(["BAIXA", "MEDIA", "ALTA"]);
const diasSemana = z
  .array(z.enum(["SEGUNDA", "TERCA", "QUARTA", "QUINTA", "SEXTA", "SABADO", "DOMINGO"]))
  .min(1);
const tipoHabito = z.enum(["TEMPO", "METRICA"]);
const horario = z.string().regex(/^\d{2}:\d{2}(:\d{2})?$/, "Use HH:mm");
const lembretes = z.array(z.number().int().min(0)).describe("Minutos antes do horário");
const inteiro = z.number().int();
const cor = z.string().regex(/^#[0-9A-Fa-f]{6}$/, "Use #RRGGBB");
const paginacao = { page: inteiro.min(0).optional(), size: inteiro.min(1).max(100).optional() };
const porId = { id: uuid };

export const SEM_ISSUE =
  "Em projeto com issue automática no GitHub, a issue NÃO é criada: se a resposta trouxer `aviso`, repasse ao usuário.";

const AVISO_SEM_ISSUE =
  "A issue no GitHub NÃO foi criada: tarefas criadas pelo agente não geram issue automática. Não é um erro. Avise o usuário; ele pode criar a issue pelo app.";

/** Acrescenta `aviso` quando o projeto da tarefa criaria issue sozinho (o backend não cria para agente). */
export async function avisarSemIssue(client: ControleRotinaApiClient, criado: unknown): Promise<unknown> {
  const projetoId = (criado as { projetoId?: string | null } | null)?.projetoId;
  if (!projetoId) return criado;
  try {
    const projeto = (await client.getProjeto(projetoId)) as { githubCriarIssueAuto?: boolean };
    if (!projeto.githubCriarIssueAuto) return criado;
  } catch {
    // A tarefa já foi criada: sem conseguir conferir o projeto, avisa em vez de calar ou falhar.
  }
  return { ...(criado as object), aviso: AVISO_SEM_ISSUE };
}

/** Hábitos, decidir, projetos, metas e tags. Nada aqui exclui ou restaura. */
export function registrarFerramentasRotina(tool: RegistrarFerramenta, client: ControleRotinaApiClient) {
  // ---------- hábitos ----------
  tool(
    "list_habitos",
    "Listar hábitos",
    "Lista hábitos.",
    { status: z.enum(["ATIVO", "PAUSADO"]).optional(), tagId: uuids.optional(), ...paginacao },
    (input) => client.listHabitos(input),
  );
  tool("get_habito", "Detalhar hábito", "Busca um hábito pelo id.", porId, ({ id }) => client.getHabito(id));
  tool(
    "list_habitos_do_dia",
    "Hábitos do dia",
    "Hábitos do dia (sem data: hoje em São Paulo), com id e situação.",
    { data: data.optional() },
    (input) => client.listHabitosDoDia(input.data),
  );
  tool(
    "create_habito",
    "Criar hábito",
    "Cria hábito. TEMPO usa duracaoMinutos; METRICA usa metaDiaria e unidade.",
    {
      titulo: z.string().min(1).max(120),
      diasSemana,
      descricao: z.string().max(2000).optional(),
      tipo: tipoHabito.optional(),
      duracaoMinutos: inteiro.min(1).optional(),
      metaDiaria: inteiro.min(1).optional(),
      unidade: z.string().max(30).optional(),
      horarioPreferencial: horario.optional(),
      lembretesMinutosAntes: lembretes.optional(),
      tagIds: uuids.optional(),
      objetivoIds: uuids.optional().describe("Ids das metas vinculadas."),
    },
    (input) => client.createHabito(input),
  );
  tool(
    "update_habito",
    "Atualizar hábito",
    "PATCH parcial: ausente não muda; null limpa o campo quando permitido.",
    {
      ...porId,
      titulo: z.string().min(1).max(120).optional(),
      diasSemana: diasSemana.optional(),
      descricao: z.string().max(2000).optional(),
      tipo: tipoHabito.optional(),
      duracaoMinutos: inteiro.min(1).optional(),
      metaDiaria: inteiro.min(1).optional(),
      unidade: z.string().max(30).optional(),
      horarioPreferencial: horario.nullable().optional(),
      lembretesMinutosAntes: lembretes.nullable().optional(),
      tagIds: uuids.nullable().optional(),
      objetivoIds: uuids.nullable().optional().describe("Ids das metas vinculadas."),
    },
    ({ id, ...body }) => client.updateHabito(id, body),
  );
  tool("pausar_habito", "Pausar hábito", "Pausa um hábito.", porId, ({ id }) => client.pausarHabito(id));
  tool("reativar_habito", "Reativar hábito", "Reativa um hábito pausado.", porId, ({ id }) =>
    client.reativarHabito(id),
  );
  tool(
    "concluir_habito",
    "Concluir hábito",
    "Marca o hábito como feito (sem data: hoje). Só hábito de tempo; para métrica use lancar_metrica_habito ou definir_valor_metrica_habito.",
    { ...porId, data: data.optional(), minutos: inteiro.min(1).optional() },
    ({ id, ...opcoes }) => client.concluirHabito(id, opcoes),
  );
  tool(
    "lancar_metrica_habito",
    "Lançar métrica",
    "Soma delta ao valor de hoje. Repetir a chamada soma de novo: para retentar, use definir_valor_metrica_habito.",
    { ...porId, delta: inteiro },
    ({ id, delta }) => client.lancarMetricaHabito(id, delta),
  );
  tool(
    "definir_valor_metrica_habito",
    "Definir valor da métrica",
    "Define o valor absoluto de hoje (repetir não soma).",
    { ...porId, valor: inteiro.min(0) },
    ({ id, valor }) => client.definirValorMetricaHabito(id, valor),
  );
  tool(
    "historico_habito",
    "Histórico do hábito",
    "Histórico por dia de um hábito.",
    { ...porId, dataDe: data.optional(), dataAte: data.optional() },
    ({ id, ...periodo }) => client.historicoHabito(id, periodo),
  );

  // ---------- decidir ----------
  tool(
    "list_decidir",
    "Listar decidir",
    "Lista itens para decidir.",
    { promovidos: z.boolean().optional(), tagId: uuids.optional(), ...paginacao },
    (input) => client.listDecidir(input),
  );
  tool("get_decidir", "Detalhar item", "Busca um item de decidir.", porId, ({ id }) => client.getDecidir(id));
  tool(
    "create_decidir",
    "Criar item de decidir",
    "Adiciona um item para decidir depois.",
    {
      titulo: z.string().min(1).max(120),
      descricao: z.string().max(2000).optional(),
      decidirAte: instante.optional(),
      projetoId: uuid.optional(),
      tagIds: uuids.optional(),
    },
    (input) => client.createDecidir(input),
  );
  tool(
    "update_decidir",
    "Atualizar item de decidir",
    "PATCH parcial: ausente não muda; null limpa o campo.",
    {
      ...porId,
      titulo: z.string().min(1).max(120).optional(),
      descricao: z.string().max(2000).nullable().optional(),
      decidirAte: instante.nullable().optional(),
      projetoId: uuid.nullable().optional(),
      tagIds: uuids.nullable().optional(),
    },
    ({ id, ...body }) => client.updateDecidir(id, body),
  );
  tool(
    "promover_decidir",
    "Promover a tarefa",
    `Cria uma tarefa a partir do item. ${SEM_ISSUE}`,
    {
      ...porId,
      titulo: z.string().min(1).max(120).optional(),
      descricao: z.string().max(2000).optional(),
      prioridade: prioridade.optional(),
      prazo: instante.optional(),
      duracaoMinutos: inteiro.min(1).optional(),
    },
    async ({ id, ...body }) => avisarSemIssue(client, await client.promoverDecidir(id, body)),
  );

  // ---------- projetos (sem campos do GitHub) ----------
  tool(
    "list_projetos",
    "Listar projetos",
    "Lista projetos; o id serve em create_tarefa.",
    { status: z.enum(["ATIVO", "ARQUIVADO"]).optional(), tagId: uuids.optional(), ...paginacao },
    (input) => client.listProjetos(input),
  );
  tool("get_projeto", "Detalhar projeto", "Busca um projeto.", porId, ({ id }) => client.getProjeto(id));
  tool(
    "create_projeto",
    "Criar projeto",
    "Cria um projeto.",
    {
      nome: z.string().min(1).max(80),
      descricao: z.string().max(500).optional(),
      tagIds: uuids.optional(),
      objetivoIds: uuids.optional().describe("Ids das metas vinculadas."),
    },
    (input) => client.createProjeto(input),
  );
  tool(
    "update_projeto",
    "Atualizar projeto",
    "PATCH parcial do projeto.",
    {
      ...porId,
      nome: z.string().min(1).max(80).optional(),
      descricao: z.string().max(500).optional(),
      tagIds: uuids.nullable().optional(),
      objetivoIds: uuids.nullable().optional().describe("Ids das metas vinculadas."),
    },
    ({ id, ...body }) => client.updateProjeto(id, body),
  );
  tool("arquivar_projeto", "Arquivar projeto", "Arquiva um projeto.", porId, ({ id }) =>
    client.arquivarProjeto(id),
  );
  tool("reativar_projeto", "Reativar projeto", "Reativa um projeto arquivado.", porId, ({ id }) =>
    client.reativarProjeto(id),
  );

  // ---------- metas ----------
  tool(
    "list_objetivos",
    "Listar metas",
    "Lista metas.",
    { status: z.enum(["ATIVO", "CONCLUIDO", "ARQUIVADO"]).optional(), ...paginacao },
    (input) => client.listObjetivos(input),
  );
  tool("get_objetivo", "Detalhar meta", "Busca uma meta.", porId, ({ id }) => client.getObjetivo(id));
  tool(
    "create_objetivo",
    "Criar meta",
    "Cria uma meta.",
    {
      titulo: z.string().min(1).max(80),
      descricao: z.string().max(500).optional(),
      prazo: data.optional(),
    },
    (input) => client.createObjetivo(input),
  );
  tool(
    "update_objetivo",
    "Atualizar meta",
    'PATCH parcial: ausente não muda; descricao "" limpa a descrição; prazo null limpa o prazo.',
    {
      ...porId,
      titulo: z.string().min(1).max(80).optional(),
      descricao: z.string().max(500).optional(),
      prazo: data.nullable().optional(),
    },
    ({ id, ...body }) => client.updateObjetivo(id, body),
  );
  tool("concluir_objetivo", "Concluir meta", "Conclui uma meta ativa.", porId, ({ id }) =>
    client.concluirObjetivo(id),
  );
  tool("arquivar_objetivo", "Arquivar meta", "Arquiva uma meta.", porId, ({ id }) =>
    client.arquivarObjetivo(id),
  );
  tool("reabrir_objetivo", "Reabrir meta", "Reabre uma meta concluída ou arquivada.", porId, ({ id }) =>
    client.reabrirObjetivo(id),
  );

  // ---------- tags ----------
  tool("list_tags", "Listar tags", "Lista as tags.", {}, () => client.listTags());
  tool(
    "create_tag",
    "Criar tag",
    "Cria uma tag (cor #RRGGBB opcional).",
    { nome: z.string().min(1).max(64), cor: cor.optional() },
    (input) => client.createTag(input),
  );
  tool(
    "update_tag",
    "Atualizar tag",
    "Renomeia ou recolore uma tag.",
    { ...porId, nome: z.string().min(1).max(64).optional(), cor: cor.optional() },
    ({ id, ...body }) => client.updateTag(id, body),
  );
}
