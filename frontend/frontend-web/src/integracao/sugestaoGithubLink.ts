const PREFIXO_GITHUB = 'https://github.com/'

export interface SugestaoGithubLinkInfo {
  href: string
  rotulo: string
  nomeAcessivel: string
}

type CamposSugestao = {
  url: string
  githubRepo: string
  githubIssueNumero: number
}

/**
 * Link externo para a issue da sugestão, ou `null` se a URL não for `https://github.com/…`.
 * Mesma regra de host do vínculo de tarefa (`issueGithubLink`).
 */
export function sugestaoGithubLink(sugestao: CamposSugestao): SugestaoGithubLinkInfo | null {
  if (!sugestao.url.startsWith(PREFIXO_GITHUB)) {
    return null
  }
  const referencia = `${sugestao.githubRepo}#${sugestao.githubIssueNumero}`
  return {
    href: sugestao.url,
    rotulo: referencia,
    nomeAcessivel: `Abrir issue ${referencia} no GitHub (nova aba)`,
  }
}
