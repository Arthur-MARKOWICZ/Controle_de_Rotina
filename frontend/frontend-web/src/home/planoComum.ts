import { ApiError } from '../auth/api/authApi'
import type { CapacidadeResolvidaResponse } from '../capacidade/api/capacidadeResolvidaApi'

export function capacidadeDoDia(
  resolvidas: CapacidadeResolvidaResponse[],
  data: string,
): CapacidadeResolvidaResponse | undefined {
  return resolvidas.find((item) => item.data === data)
}

export function mensagemErro(error: unknown, fallback: string): string {
  // 409 (e demais erros) já vêm com detail/title do ProblemDetail via lerErroApi.
  if (error instanceof ApiError) {
    return error.message || fallback
  }
  if (error instanceof Error) {
    return error.message || fallback
  }
  return fallback
}
