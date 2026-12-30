import type { components } from '../../api/schema'

export type CadastroRequest = {
  nome: string
  email: string
  senha: string
}

export type LoginRequest = components['schemas']['LoginRequest']

export type AccessTokenResponse = {
  accessToken: string
}

export type UsuarioResponse = {
  id: string
  nome: string
  email: string
  xpTotal: number
  nivel: number
  xpNoNivel: number
  xpParaProximoNivel: number
  resumoEmail: boolean
  emailVerificado: boolean
}

export class ApiError extends Error {
  readonly status: number
  /** `title` do ProblemDetail, quando a API mandou um. */
  readonly title?: string
  /** Propriedades extras do ProblemDetail (ex.: `projetoId`, `githubRepoId`); vazio quando não há. */
  readonly propriedades: Record<string, unknown>

  constructor(status: number, message: string, title?: string, propriedades: Record<string, unknown> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.title = title
    this.propriedades = propriedades
  }
}

export async function cadastrarUsuario(body: CadastroRequest): Promise<UsuarioResponse> {
  const response = await fetch('/usuarios', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })

  if (!response.ok) {
    const { lerErroApi } = await import('./lerErroApi')
    throw await lerErroApi(response, 'Não foi possível concluir o cadastro.')
  }

  return (await response.json()) as UsuarioResponse
}

export async function login(body: LoginRequest): Promise<AccessTokenResponse> {
  const response = await fetch('/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    credentials: 'include',
    body: JSON.stringify(body),
  })

  if (!response.ok) {
    const { lerErroApi } = await import('./lerErroApi')
    throw await lerErroApi(response, 'Credenciais inválidas.')
  }

  return (await response.json()) as AccessTokenResponse
}

export async function logout(accessToken: string | null): Promise<void> {
  const headers = new Headers()
  if (accessToken) {
    headers.set('Authorization', `Bearer ${accessToken}`)
  }
  await fetch('/auth/logout', {
    method: 'POST',
    credentials: 'include',
    headers,
  })
}

/** 2xx sem corpo (202/204). Corpo HTML (proxy sem o prefixo) ou JSON inválido vira ApiError, não sucesso. */
async function exigirSucessoSemCorpo(response: Response): Promise<void> {
  const { readApiJson } = await import('../session/apiClient')
  if ((await response.clone().text()).trim()) {
    await readApiJson<unknown>(response)
  }
}

/** Pede o link de redefinição. A API responde 202 exista a conta ou não. */
export async function esqueciSenha(email: string): Promise<void> {
  const response = await fetch('/auth/senha/esqueci', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ email }),
  })
  if (!response.ok) {
    const { lerErroApi } = await import('./lerErroApi')
    throw await lerErroApi(response, 'Não foi possível enviar o pedido.')
  }
  await exigirSucessoSemCorpo(response)
}

/** Troca a senha com o token do link. Token inválido, expirado ou usado: 400. */
export async function redefinirSenha(token: string, novaSenha: string): Promise<void> {
  const response = await fetch('/auth/senha/redefinir', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ token, novaSenha }),
  })
  if (!response.ok) {
    const { lerErroApi } = await import('./lerErroApi')
    throw await lerErroApi(response, 'Não foi possível redefinir a senha.')
  }
  await exigirSucessoSemCorpo(response)
}

/** Confirma o e-mail com o token do link. Token inválido, expirado ou usado: 400. */
export async function confirmarEmail(token: string): Promise<void> {
  const response = await fetch('/auth/email/confirmar', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ token }),
  })
  if (!response.ok) {
    const { lerErroApi } = await import('./lerErroApi')
    throw await lerErroApi(response, 'Não foi possível confirmar o e-mail.')
  }
  await exigirSucessoSemCorpo(response)
}
