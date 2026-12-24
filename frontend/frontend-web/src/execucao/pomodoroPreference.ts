export const POMODORO_STORAGE_KEY = 'controle-rotina:pomodoro'
export const POMODORO_CICLO_STORAGE_KEY = 'controle-rotina:pomodoro-ciclo'

export type PreferenciaPomodoro = {
  ligado: boolean
  focoMin: number
  pausaCurtaMin: number
  pausaLongaMin: number
  ciclos: number
}

export const POMODORO_PADRAO: PreferenciaPomodoro = {
  ligado: false,
  focoMin: 25,
  pausaCurtaMin: 5,
  pausaLongaMin: 15,
  ciclos: 4,
}

export const LIMITES_POMODORO = {
  focoMin: { min: 5, max: 90 },
  pausaCurtaMin: { min: 1, max: 30 },
  pausaLongaMin: { min: 5, max: 60 },
  ciclos: { min: 2, max: 8 },
} as const

export type CicloPomodoroSalvo = {
  execucaoId: string
  ciclosFocoFeitos: number
  focoSegundosInicioCiclo: number
  /** Anotado ao pausar, com o relógio local (o do servidor pode divergir). */
  pausa?: { iniciadaEm: string; fechaCiclo: boolean }
}

function inteiroNoLimite(valor: unknown, min: number, max: number, padrao: number): number {
  if (typeof valor !== 'number' || !Number.isInteger(valor) || valor < min || valor > max) {
    return padrao
  }
  return valor
}

export function normalizarPreferenciaPomodoro(bruto: unknown): PreferenciaPomodoro {
  if (bruto === null || typeof bruto !== 'object') {
    return { ...POMODORO_PADRAO }
  }
  const obj = bruto as Record<string, unknown>
  return {
    ligado: obj.ligado === true,
    focoMin: inteiroNoLimite(obj.focoMin, 5, 90, POMODORO_PADRAO.focoMin),
    pausaCurtaMin: inteiroNoLimite(obj.pausaCurtaMin, 1, 30, POMODORO_PADRAO.pausaCurtaMin),
    pausaLongaMin: inteiroNoLimite(obj.pausaLongaMin, 5, 60, POMODORO_PADRAO.pausaLongaMin),
    ciclos: inteiroNoLimite(obj.ciclos, 2, 8, POMODORO_PADRAO.ciclos),
  }
}

export function preferenciaPomodoroValida(pref: PreferenciaPomodoro): boolean {
  return (
    Number.isInteger(pref.focoMin) &&
    pref.focoMin >= 5 &&
    pref.focoMin <= 90 &&
    Number.isInteger(pref.pausaCurtaMin) &&
    pref.pausaCurtaMin >= 1 &&
    pref.pausaCurtaMin <= 30 &&
    Number.isInteger(pref.pausaLongaMin) &&
    pref.pausaLongaMin >= 5 &&
    pref.pausaLongaMin <= 60 &&
    Number.isInteger(pref.ciclos) &&
    pref.ciclos >= 2 &&
    pref.ciclos <= 8
  )
}

export function lerPreferenciaPomodoro(): PreferenciaPomodoro {
  try {
    const bruto = localStorage.getItem(POMODORO_STORAGE_KEY)
    if (bruto == null) {
      return { ...POMODORO_PADRAO }
    }
    return normalizarPreferenciaPomodoro(JSON.parse(bruto) as unknown)
  } catch {
    return { ...POMODORO_PADRAO }
  }
}

export function salvarPreferenciaPomodoro(preferencia: PreferenciaPomodoro): boolean {
  if (!preferenciaPomodoroValida(preferencia)) {
    return false
  }
  try {
    localStorage.setItem(POMODORO_STORAGE_KEY, JSON.stringify(preferencia))
    return true
  } catch {
    return false
  }
}

/** Sem estado salvo: ciclos fechados e início do ciclo atual a partir do foco acumulado. */
export function derivarCicloDoFoco(
  segundosFoco: number,
  focoMin: number,
): { ciclosFocoFeitos: number; focoSegundosInicioCiclo: number } {
  const duracao = Math.max(1, focoMin) * 60
  const foco = Math.max(0, Math.floor(segundosFoco))
  if (foco === 0) {
    return { ciclosFocoFeitos: 0, focoSegundosInicioCiclo: 0 }
  }
  const ciclosFocoFeitos = Math.floor((foco - 1) / duracao)
  return {
    ciclosFocoFeitos,
    focoSegundosInicioCiclo: ciclosFocoFeitos * duracao,
  }
}

export function lerCicloPomodoro(execucaoId: string): CicloPomodoroSalvo | null {
  try {
    const bruto = localStorage.getItem(POMODORO_CICLO_STORAGE_KEY)
    if (bruto == null) {
      return null
    }
    const obj = JSON.parse(bruto) as CicloPomodoroSalvo
    if (obj.execucaoId !== execucaoId) {
      return null
    }
    if (!Number.isInteger(obj.ciclosFocoFeitos) || obj.ciclosFocoFeitos < 0) {
      return null
    }
    if (!Number.isInteger(obj.focoSegundosInicioCiclo) || obj.focoSegundosInicioCiclo < 0) {
      return null
    }
    return obj
  } catch {
    return null
  }
}

export function salvarCicloPomodoro(ciclo: CicloPomodoroSalvo): void {
  try {
    localStorage.setItem(POMODORO_CICLO_STORAGE_KEY, JSON.stringify(ciclo))
  } catch {
    /* storage indisponível */
  }
}

export function duracaoPausaMinutos(ciclosFocoFeitos: number, pref: PreferenciaPomodoro): number {
  if (ciclosFocoFeitos > 0 && ciclosFocoFeitos % pref.ciclos === 0) {
    return pref.pausaLongaMin
  }
  return pref.pausaCurtaMin
}
