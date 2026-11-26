import type { TarefaResponse } from './api/tarefaApi'

const PREFIXO_GITHUB = 'https://github.com/'

export interface IssueGithubLinkInfo {
  href: string
  rotulo: string
  nomeAcessivel: string
}

type CamposVinculo = Partial<Pick<TarefaResponse, 'githubRepo' | 'githubIssueNumero' | 'githubIssueUrl'>>

/**
 * Link para a issue vinculada, ou `null` quando não há vínculo válido.
 * Só aceita `https://github.com/…`: defesa contra `javascript:` ou outro host vindo da API.
 */
export function issueGithubLink(tarefa: CamposVinculo): IssueGithubLinkInfo | null {
  const { githubRepo, githubIssueNumero, githubIssueUrl } = tarefa
  if (!githubIssueUrl || !githubIssueUrl.startsWith(PREFIXO_GITHUB)) {
    return null
  }
  if (typeof githubIssueNumero !== 'number' || githubIssueNumero < 1) {
    return null
  }
  const referencia = githubRepo ? `${githubRepo}#${githubIssueNumero}` : `#${githubIssueNumero}`
  return {
    href: githubIssueUrl,
    rotulo: `Issue #${githubIssueNumero}`,
    nomeAcessivel: `Abrir issue ${referencia} no GitHub (nova aba)`,
  }
}
