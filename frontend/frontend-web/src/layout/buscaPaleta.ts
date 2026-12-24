import type { Pagina } from '../api/pagina'
import { listarHabitos, listarHabitosDoDia, type HabitoResponse } from '../habito/api/habitoApi'
import { listarProjetos, type ProjetoResponse } from '../projeto/api/projetoApi'
import { listarTarefas, type TarefaResponse } from '../tarefa/api/tarefaApi'
import { STATUS_SESSAO } from '../tarefa/sessaoTarefa'

export type ItensPaleta = {
  tarefas: TarefaResponse[]
  projetos: ProjetoResponse[]
  habitos: HabitoResponse[]
  /** Hábitos já cumpridos hoje; `null` se a consulta falhou (não se sabe quais estão pendentes). */
  feitosHoje: Set<string> | null
  /** Alguma das listas falhou: a busca não cobre tudo. */
  incompleto: boolean
}

export function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
}

async function todasAsPaginas<T extends { id: string }>(buscar: (page: number) => Promise<Pagina<T>>): Promise<T[]> {
  // Por id: um item pode vir em duas páginas se a lista muda (ou empata) entre elas.
  const itens = new Map<string, T>()
  for (let page = 0; ; page++) {
    const resposta = await buscar(page)
    for (const item of resposta.content) {
      itens.set(item.id, item)
    }
    if (page + 1 >= resposta.page.totalPages) {
      return [...itens.values()]
    }
  }
}

/** shortcut: baixa tudo e filtra no cliente; se passar de poucas páginas, buscar por `?q=` no servidor. */
export async function carregarItensPaleta(): Promise<ItensPaleta> {
  const [tarefas, projetos, habitos, doDia] = await Promise.allSettled([
    todasAsPaginas((page) => listarTarefas({ status: STATUS_SESSAO, page, size: 100 })),
    todasAsPaginas((page) => listarProjetos({ status: 'ATIVO', page, size: 100 })),
    todasAsPaginas((page) => listarHabitos({ page, size: 100 })),
    listarHabitosDoDia(),
  ])
  return {
    tarefas: tarefas.status === 'fulfilled' ? tarefas.value : [],
    projetos: projetos.status === 'fulfilled' ? projetos.value : [],
    habitos: habitos.status === 'fulfilled' ? habitos.value : [],
    feitosHoje:
      doDia.status === 'fulfilled'
        ? new Set(doDia.value.filter((h) => h.cumprido).map((h) => h.id))
        : null,
    incompleto: [tarefas, projetos, habitos, doDia].some((r) => r.status === 'rejected'),
  }
}
