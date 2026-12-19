import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import { AvisoIssueAutoErro, IssueGithubLink } from './IssueGithubLink'

const URL = 'https://github.com/dono/repo/issues/12'

describe('AvisoIssueAutoErro', () => {
  it('permissão ausente explica o motivo e lembra do fluxo manual', () => {
    render(<AvisoIssueAutoErro tarefa={{ githubRepo: null, githubIssueAutoErro: 'PERMISSAO_AUSENTE' }} />)

    expect(screen.getByRole('status')).toHaveTextContent(/permissão de escrita em Issues/i)
    expect(screen.getByRole('status')).toHaveTextContent(/criá-la manualmente/i)
  })

  it('GitHub indisponível explica o motivo', () => {
    render(<AvisoIssueAutoErro tarefa={{ githubRepo: null, githubIssueAutoErro: 'GITHUB_INDISPONIVEL' }} />)

    expect(screen.getByRole('status')).toHaveTextContent(/github estava indisponível/i)
  })

  it('projeto sem repo explica o motivo', () => {
    render(<AvisoIssueAutoErro tarefa={{ githubRepo: null, githubIssueAutoErro: 'PROJETO_SEM_REPO' }} />)

    expect(screen.getByRole('status')).toHaveTextContent(/não tem um repositório ligado/i)
  })

  it('código desconhecido ainda avisa, sem inventar motivo', () => {
    render(<AvisoIssueAutoErro tarefa={{ githubRepo: null, githubIssueAutoErro: 'NOVO_CODIGO' }} />)

    expect(screen.getByRole('status')).toHaveTextContent('A issue não foi criada automaticamente. Você pode criá-la manualmente.')
  })

  it('sem falha registrada (null) não mostra aviso', () => {
    render(<AvisoIssueAutoErro tarefa={{ githubRepo: null, githubIssueAutoErro: null }} />)

    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('resposta antiga sem o campo não mostra aviso', () => {
    render(<AvisoIssueAutoErro tarefa={{}} />)

    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('tarefa já vinculada não mostra aviso mesmo com código residual', () => {
    render(<AvisoIssueAutoErro tarefa={{ githubRepo: 'dono/repo', githubIssueAutoErro: 'GITHUB_INDISPONIVEL' }} />)

    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })
})

describe('IssueGithubLink', () => {
  it('renderiza o link para a issue vinculada', () => {
    render(<IssueGithubLink tarefa={{ githubRepo: 'dono/repo', githubIssueNumero: 12, githubIssueUrl: URL }} />)

    expect(screen.getByRole('link', { name: /dono\/repo#12/ })).toHaveAttribute('href', URL)
  })

  it('não renderiza nada sem vínculo', () => {
    const { container } = render(<IssueGithubLink tarefa={{}} />)

    expect(container).toBeEmptyDOMElement()
  })
})
