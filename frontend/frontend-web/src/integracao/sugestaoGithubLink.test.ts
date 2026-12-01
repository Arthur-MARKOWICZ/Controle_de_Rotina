import { describe, expect, it } from 'vitest'

import { sugestaoGithubLink } from './sugestaoGithubLink'

describe('sugestaoGithubLink', () => {
  it('aceita URL https://github.com/…', () => {
    expect(
      sugestaoGithubLink({
        url: 'https://github.com/dono/app/issues/12',
        githubRepo: 'dono/app',
        githubIssueNumero: 12,
      }),
    ).toEqual({
      href: 'https://github.com/dono/app/issues/12',
      rotulo: 'dono/app#12',
      nomeAcessivel: 'Abrir issue dono/app#12 no GitHub (nova aba)',
    })
  })

  it('rejeita host diferente de github.com', () => {
    expect(
      sugestaoGithubLink({
        url: 'https://evil.example/dono/app/issues/12',
        githubRepo: 'dono/app',
        githubIssueNumero: 12,
      }),
    ).toBeNull()
  })

  it('rejeita javascript: e http sem TLS', () => {
    expect(
      sugestaoGithubLink({
        url: 'javascript:alert(1)',
        githubRepo: 'dono/app',
        githubIssueNumero: 1,
      }),
    ).toBeNull()
    expect(
      sugestaoGithubLink({
        url: 'http://github.com/dono/app/issues/1',
        githubRepo: 'dono/app',
        githubIssueNumero: 1,
      }),
    ).toBeNull()
  })
})
