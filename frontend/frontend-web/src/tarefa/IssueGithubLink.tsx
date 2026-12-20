import { GithubLogoIcon } from '@phosphor-icons/react'

import type { TarefaResponse } from './api/tarefaApi'
import { issueGithubLink } from './issueGithubLink'

type Props = {
  tarefa: Partial<Pick<TarefaResponse, 'githubRepo' | 'githubIssueNumero' | 'githubIssueUrl'>>
  className?: string
}

/** Link externo para a issue vinculada à tarefa. Não renderiza nada sem vínculo válido. */
export function IssueGithubLink({ tarefa, className }: Props) {
  const link = issueGithubLink(tarefa)
  if (!link) {
    return null
  }
  return (
    <a
      href={link.href}
      target="_blank"
      rel="noopener noreferrer"
      aria-label={link.nomeAcessivel}
      title={link.nomeAcessivel}
      className={['badge badge--issue', className].filter(Boolean).join(' ')}
    >
      <GithubLogoIcon aria-hidden />
      {link.rotulo}
    </a>
  )
}

const MOTIVO_FALHA: Record<string, string> = {
  PERMISSAO_AUSENTE: 'o App do GitHub está sem permissão de escrita em Issues',
  GITHUB_INDISPONIVEL: 'o GitHub estava indisponível',
  PROJETO_SEM_REPO: 'o projeto não tem um repositório ligado',
}

/** Aviso de que a criação automática da issue falhou; o botão manual de criar issue continua disponível. */
export function AvisoIssueAutoErro({
  tarefa,
}: {
  tarefa: Partial<Pick<TarefaResponse, 'githubRepo' | 'githubIssueAutoErro'>>
}) {
  if (!tarefa.githubIssueAutoErro || tarefa.githubRepo) {
    return null
  }
  const motivo = MOTIVO_FALHA[tarefa.githubIssueAutoErro]
  return (
    <p className="tarefa-ficha__issue-aviso" role="status">
      A issue não foi criada automaticamente{motivo ? `: ${motivo}` : ''}. Você pode criá-la manualmente.
    </p>
  )
}
