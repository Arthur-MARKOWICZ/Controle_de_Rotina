import { describe, expect, it } from 'vitest'

import { issueGithubLink } from './issueGithubLink'

const URL = 'https://github.com/dono/repo/issues/12'

describe('issueGithubLink', () => {
  it('monta href, rótulo e nome acessível para vínculo válido', () => {
    expect(
      issueGithubLink({ githubRepo: 'dono/repo', githubIssueNumero: 12, githubIssueUrl: URL }),
    ).toEqual({
      href: URL,
      rotulo: 'Issue #12',
      nomeAcessivel: 'Abrir issue dono/repo#12 no GitHub (nova aba)',
    })
  })

  it('devolve null quando os campos vêm null', () => {
    expect(
      issueGithubLink({ githubRepo: null, githubIssueNumero: null, githubIssueUrl: null }),
    ).toBeNull()
  })

  it('devolve null quando os campos estão ausentes (resposta antiga)', () => {
    expect(issueGithubLink({})).toBeNull()
  })

  it('devolve null quando o número falta mesmo com URL válida', () => {
    expect(
      issueGithubLink({ githubRepo: 'dono/repo', githubIssueNumero: null, githubIssueUrl: URL }),
    ).toBeNull()
  })

  it('usa só o número no nome acessível quando o repo falta', () => {
    expect(issueGithubLink({ githubIssueNumero: 12, githubIssueUrl: URL })?.nomeAcessivel).toBe(
      'Abrir issue #12 no GitHub (nova aba)',
    )
  })

  it('recusa URL com esquema javascript:', () => {
    expect(
      issueGithubLink({ githubRepo: 'dono/repo', githubIssueNumero: 12, githubIssueUrl: 'javascript:alert(1)' }),
    ).toBeNull()
  })

  it('recusa http sem TLS', () => {
    expect(
      issueGithubLink({
        githubRepo: 'dono/repo',
        githubIssueNumero: 12,
        githubIssueUrl: 'http://github.com/dono/repo/issues/12',
      }),
    ).toBeNull()
  })

  it('recusa host diferente do GitHub, inclusive prefixo enganoso', () => {
    expect(
      issueGithubLink({
        githubRepo: 'dono/repo',
        githubIssueNumero: 12,
        githubIssueUrl: 'https://evil.example/dono/repo/issues/12',
      }),
    ).toBeNull()
    expect(
      issueGithubLink({
        githubRepo: 'dono/repo',
        githubIssueNumero: 12,
        githubIssueUrl: 'https://github.com.evil.example/dono/repo/issues/12',
      }),
    ).toBeNull()
  })
})
