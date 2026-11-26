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
