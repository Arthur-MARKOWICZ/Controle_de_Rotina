import { listarProjetos, type ProjetoResponse, type StatusProjeto } from './api/projetoApi'

async function todasAsPaginas(status: StatusProjeto): Promise<ProjetoResponse[]> {
  const projetos: ProjetoResponse[] = []
  for (let page = 0; ; page++) {
    const resposta = await listarProjetos({ status, page, size: 100 })
    projetos.push(...resposta.content)
    if (page + 1 >= resposta.page.totalPages) {
      return projetos
    }
  }
}

/** Ativos e arquivados, todas as páginas: o backend assume ATIVO sem `status` e limita a página a 100. Falha em qualquer página rejeita. */
export async function listarTodosProjetos(): Promise<ProjetoResponse[]> {
  return (await Promise.all([todasAsPaginas('ATIVO'), todasAsPaginas('ARQUIVADO')])).flat()
}
