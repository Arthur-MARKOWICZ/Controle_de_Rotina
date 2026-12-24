import { beforeEach, describe, expect, it } from 'vitest'

import {
  POMODORO_PADRAO,
  POMODORO_STORAGE_KEY,
  derivarCicloDoFoco,
  duracaoPausaMinutos,
  lerCicloPomodoro,
  lerPreferenciaPomodoro,
  preferenciaPomodoroValida,
  salvarCicloPomodoro,
  salvarPreferenciaPomodoro,
} from './pomodoroPreference'

describe('pomodoroPreference', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('começa desligado com 25/5/15 e 4 ciclos', () => {
    expect(lerPreferenciaPomodoro()).toEqual(POMODORO_PADRAO)
    expect(localStorage.getItem(POMODORO_STORAGE_KEY)).toBeNull()
  })

  it('persiste preferência válida', () => {
    const pref = { ...POMODORO_PADRAO, ligado: true, focoMin: 30 }
    expect(salvarPreferenciaPomodoro(pref)).toBe(true)
    expect(lerPreferenciaPomodoro()).toEqual(pref)
  })

  it('JSON inválido volta ao padrão', () => {
    localStorage.setItem(POMODORO_STORAGE_KEY, '{')
    expect(lerPreferenciaPomodoro()).toEqual(POMODORO_PADRAO)
  })

  it('valor fora do limite no storage cai no padrão daquele campo', () => {
    localStorage.setItem(
      POMODORO_STORAGE_KEY,
      JSON.stringify({ ligado: true, focoMin: 2, pausaCurtaMin: 5, pausaLongaMin: 15, ciclos: 4 }),
    )
    expect(lerPreferenciaPomodoro().focoMin).toBe(25)
    expect(lerPreferenciaPomodoro().ligado).toBe(true)
  })

  it('recusa salvar limites inválidos sem gravar', () => {
    expect(salvarPreferenciaPomodoro({ ...POMODORO_PADRAO, focoMin: 4 })).toBe(false)
    expect(salvarPreferenciaPomodoro({ ...POMODORO_PADRAO, pausaCurtaMin: 0 })).toBe(false)
    expect(salvarPreferenciaPomodoro({ ...POMODORO_PADRAO, pausaLongaMin: 61 })).toBe(false)
    expect(salvarPreferenciaPomodoro({ ...POMODORO_PADRAO, ciclos: 9 })).toBe(false)
    expect(localStorage.getItem(POMODORO_STORAGE_KEY)).toBeNull()
  })

  it('preferenciaPomodoroValida aceita os extremos', () => {
    expect(
      preferenciaPomodoroValida({
        ligado: true,
        focoMin: 5,
        pausaCurtaMin: 1,
        pausaLongaMin: 5,
        ciclos: 2,
      }),
    ).toBe(true)
    expect(
      preferenciaPomodoroValida({
        ligado: false,
        focoMin: 90,
        pausaCurtaMin: 30,
        pausaLongaMin: 60,
        ciclos: 8,
      }),
    ).toBe(true)
  })

  it('ciclo salvo só vale para a mesma execução', () => {
    salvarCicloPomodoro({ execucaoId: 'e-1', ciclosFocoFeitos: 2, focoSegundosInicioCiclo: 1500 })
    expect(lerCicloPomodoro('e-1')?.ciclosFocoFeitos).toBe(2)
    expect(lerCicloPomodoro('e-2')).toBeNull()
  })

  it('pausa longa a cada N ciclos', () => {
    expect(duracaoPausaMinutos(1, POMODORO_PADRAO)).toBe(5)
    expect(duracaoPausaMinutos(4, POMODORO_PADRAO)).toBe(15)
    expect(duracaoPausaMinutos(0, POMODORO_PADRAO)).toBe(5)
  })

  it('deriva ciclo do foco acumulado quando não há estado salvo', () => {
    expect(derivarCicloDoFoco(0, 25)).toEqual({ ciclosFocoFeitos: 0, focoSegundosInicioCiclo: 0 })
    expect(derivarCicloDoFoco(25 * 60, 25)).toEqual({
      ciclosFocoFeitos: 0,
      focoSegundosInicioCiclo: 0,
    })
    expect(derivarCicloDoFoco(25 * 60 + 1, 25)).toEqual({
      ciclosFocoFeitos: 1,
      focoSegundosInicioCiclo: 25 * 60,
    })
  })
})
