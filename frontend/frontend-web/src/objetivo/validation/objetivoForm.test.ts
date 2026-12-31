import { describe, expect, it } from 'vitest'

import {
  OBJETIVO_FORM_VAZIO,
  primeiroErroObjetivo,
  montarAlvo,
  validarObjetivoForm,
  type ObjetivoFormValues,
} from './objetivoForm'

const HOJE = '2026-11-17'

function form(parcial: Partial<ObjetivoFormValues>): ObjetivoFormValues {
  return { ...OBJETIVO_FORM_VAZIO, ...parcial }
}

describe('validarObjetivoForm', () => {
  it('aceita título com descrição e prazo futuro', () => {
    const erros = validarObjetivoForm(
      form({ titulo: 'Perder 5 kg', descricao: 'Correr 3x', prazo: '2026-12-31' }),
      { hojeIso: HOJE },
    )
    expect(erros).toEqual({})
    expect(primeiroErroObjetivo(erros)).toBeNull()
  })

  it('aceita prazo igual a hoje e prazo vazio', () => {
    expect(validarObjetivoForm(form({ titulo: 'X', prazo: HOJE }), { hojeIso: HOJE })).toEqual({})
    expect(validarObjetivoForm(form({ titulo: 'X', prazo: '' }), { hojeIso: HOJE })).toEqual({})
  })

  it('aceita prazo vencido quando é o prazo original do objetivo', () => {
    const erros = validarObjetivoForm(form({ titulo: 'X', prazo: '2026-11-30' }), {
      hojeIso: '2026-12-05',
      prazoOriginal: '2026-11-30',
    })
    expect(erros).toEqual({})
  })

  it('aceita título com exatamente 80 caracteres e espaços nas pontas', () => {
    const erros = validarObjetivoForm(form({ titulo: `  ${'a'.repeat(80)}  ` }), { hojeIso: HOJE })
    expect(erros.titulo).toBeUndefined()
  })

  it('rejeita título só de espaços', () => {
    const erros = validarObjetivoForm(form({ titulo: '   ' }), { hojeIso: HOJE })
    expect(erros.titulo).toBe('Informe o título da meta.')
    expect(primeiroErroObjetivo(erros)).toBe('Informe o título da meta.')
  })

  it('rejeita título com 81 caracteres', () => {
    const erros = validarObjetivoForm(form({ titulo: 'a'.repeat(81) }), { hojeIso: HOJE })
    expect(erros.titulo).toBe('O título deve ter no máximo 80 caracteres.')
  })

  it('rejeita descrição com 501 caracteres', () => {
    const erros = validarObjetivoForm(form({ titulo: 'X', descricao: 'd'.repeat(501) }), {
      hojeIso: HOJE,
    })
    expect(erros.descricao).toBe('A descrição deve ter no máximo 500 caracteres.')
  })

  it('rejeita prazo de ontem num objetivo novo', () => {
    const erros = validarObjetivoForm(form({ titulo: 'X', prazo: '2026-11-16' }), { hojeIso: HOJE })
    expect(erros.prazo).toBe('O prazo não pode estar no passado.')
  })

  it('rejeita trocar o prazo por outro dia no passado', () => {
    const erros = validarObjetivoForm(form({ titulo: 'X', prazo: '2026-12-01' }), {
      hojeIso: '2026-12-05',
      prazoOriginal: '2026-11-30',
    })
    expect(erros.prazo).toBe('O prazo não pode estar no passado.')
  })

  it('rejeita prazo fora do formato de data', () => {
    const erros = validarObjetivoForm(form({ titulo: 'X', prazo: '31/12/2026' }), { hojeIso: HOJE })
    expect(erros.prazo).toBe('Informe uma data válida.')
  })

})

describe('início e alvo', () => {
  const base = { ...OBJETIVO_FORM_VAZIO, titulo: 'Ler' }
  const validar = (parcial: Partial<typeof base>) =>
    validarObjetivoForm({ ...base, ...parcial }, { hojeIso: '2027-03-10' })

  it('aceita início no passado e igual ao prazo', () => {
    expect(validar({ inicio: '2027-01-01' })).toEqual({})
    expect(validar({ inicio: '2027-12-31', prazo: '2027-12-31' })).toEqual({})
  })

  it('recusa início depois do prazo', () => {
    expect(validar({ inicio: '2027-06-02', prazo: '2027-06-01' }).inicio).toBe(
      'O início não pode ser depois do prazo.',
    )
  })

  it('aceita alvo vazio e alvo completo nos limites', () => {
    expect(validar({})).toEqual({})
    expect(validar({ alvoValor: '1', alvoUnidade: 'u'.repeat(30) })).toEqual({})
    expect(validar({ alvoValor: ' 10000000 ', alvoUnidade: 'km' })).toEqual({})
  })

  it('aponta a unidade quando há valor sem unidade', () => {
    expect(validar({ alvoValor: '12', alvoUnidade: '  ' }).alvoUnidade).toBe('Informe a unidade do alvo.')
  })

  it.each(['', '0', '-1', '1,5', '1.5', '10000001', 'doze'])(
    'aponta o valor "%s" com unidade preenchida',
    (alvoValor) => {
      expect(validar({ alvoValor, alvoUnidade: 'livros' }).alvoValor).toBe(
        'Informe um número inteiro de 1 a 10.000.000.',
      )
    },
  )

  it('recusa unidade com 31 caracteres', () => {
    expect(validar({ alvoValor: '1', alvoUnidade: 'u'.repeat(31) }).alvoUnidade).toBe(
      'A unidade deve ter no máximo 30 caracteres.',
    )
  })

  it('monta o alvo da requisição, ou null sem alvo', () => {
    expect(montarAlvo({ ...base, alvoValor: ' 12 ', alvoUnidade: ' livros ' })).toEqual({
      valor: 12,
      unidade: 'livros',
    })
    expect(montarAlvo(base)).toBeNull()
  })

  const doHabito = { ...base, alvoFonte: 'HABITO', alvoValor: '500', alvoHabitoId: 'hab-1' } as const

  it('monta o alvo com o hábito e sem unidade', () => {
    expect(montarAlvo({ ...doHabito, alvoUnidade: 'sobra' })).toEqual({ valor: 500, habitoId: 'hab-1' })
    expect(validar(doHabito)).toEqual({})
  })

  it('exige a escolha do hábito quando há valor', () => {
    expect(validar({ ...doHabito, alvoHabitoId: '' }).alvoHabito).toBe('Escolha o hábito.')
  })

  it('exige o valor quando há hábito escolhido', () => {
    expect(validar({ ...doHabito, alvoValor: '' }).alvoValor).toBe(
      'Informe um número inteiro de 1 a 10.000.000.',
    )
  })

  it('só trocar a fonte, sem valor nem hábito, continua sem alvo', () => {
    const vazio = { ...doHabito, alvoValor: '', alvoHabitoId: '' }

    expect(validar(vazio)).toEqual({})
    expect(montarAlvo(vazio)).toBeNull()
  })
})
