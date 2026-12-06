import { describe, expect, it } from 'vitest'

import type { DiaSemana } from '../../capacidade/api/capacidadeSemanalApi'
import {
  ATALHOS_DIAS,
  formularioAlterado,
  HABITO_FORM_VAZIO,
  mesmoConjuntoDias,
  primeiroErroHabito,
  rotuloDiasSemana,
  validarHabitoForm,
} from './habitoForm'

describe('validarHabitoForm (T2)', () => {
  it('exige pelo menos um dia da semana', () => {
    const erros = validarHabitoForm({
      ...HABITO_FORM_VAZIO,
      titulo: 'Correr',
      duracaoMinutos: 30,
      diasSemana: [],
    })
    expect(erros.diasSemana).toMatch(/pelo menos um dia/i)
  })

  it('exige duração múltipla de 15 e ≥ 15', () => {
    expect(
      validarHabitoForm({
        ...HABITO_FORM_VAZIO,
        titulo: 'Correr',
        duracaoMinutos: 20,
        diasSemana: ['SEGUNDA'],
      }).duracaoMinutos,
    ).toMatch(/múltiplo de 15/i)

    expect(
      validarHabitoForm({
        ...HABITO_FORM_VAZIO,
        titulo: 'Correr',
        duracaoMinutos: 10,
        diasSemana: ['SEGUNDA'],
      }).duracaoMinutos,
    ).toMatch(/múltiplo de 15/i)
  })

  it('aceita formulário válido', () => {
    const erros = validarHabitoForm({
      ...HABITO_FORM_VAZIO,
      titulo: 'Meditar',
      descricao: '',
      duracaoMinutos: 15,
      diasSemana: ['SEGUNDA', 'QUARTA'],
      horarioPreferencial: '07:30',
    })
    expect(erros).toEqual({})
  })

  it('rejeita título vazio sem alterar o valor original', () => {
    const values = { ...HABITO_FORM_VAZIO, titulo: '   ', duracaoMinutos: 30, diasSemana: ['SEGUNDA' as const] }
    const erros = validarHabitoForm(values)
    expect(erros.titulo).toMatch(/título/i)
    expect(values.titulo).toBe('   ')
  })

  it('rejeita título acima de 120 caracteres', () => {
    expect(
      validarHabitoForm({
        ...HABITO_FORM_VAZIO,
        titulo: 'A'.repeat(121),
        duracaoMinutos: 30,
        diasSemana: ['SEGUNDA'],
      }).titulo,
    ).toMatch(/120/)
  })

  it('rejeita descrição acima de 2000 e horário inválido', () => {
    const erros = validarHabitoForm({
      ...HABITO_FORM_VAZIO,
      titulo: 'Correr',
      descricao: 'x'.repeat(2001),
      duracaoMinutos: 30,
      diasSemana: ['SEGUNDA'],
      horarioPreferencial: '7:30',
    })
    expect(erros.descricao).toMatch(/2000/)
    expect(erros.horarioPreferencial).toMatch(/horário válido/i)
  })

  it('primeiroErroHabito devolve o primeiro campo e null quando vazio', () => {
    expect(primeiroErroHabito({ titulo: 'Informe o título.' })).toBe('Informe o título.')
    expect(primeiroErroHabito({})).toBeNull()
  })

  it('rotuloDiasSemana ordena e ignora lista vazia', () => {
    expect(rotuloDiasSemana([])).toBe('')
    expect(rotuloDiasSemana(['DOMINGO', 'SEGUNDA'])).toBe('Seg, Dom')
  })

  describe('hábito por quantidade', () => {
    const metrica = {
      ...HABITO_FORM_VAZIO,
      tipo: 'METRICA' as const,
      titulo: 'Ler',
      unidade: 'páginas',
      metaDiaria: 20,
      diasSemana: ['SEGUNDA' as const],
    }

    it('aceita unidade e meta válidas sem exigir duração', () => {
      expect(validarHabitoForm({ ...metrica, duracaoMinutos: '' })).toEqual({})
    })

    it.each([['' as const], [0], [100001]])('rejeita meta %s', (meta) => {
      const erros = validarHabitoForm({ ...metrica, metaDiaria: meta })
      expect(erros.metaDiaria).toBe('Informe uma meta entre 1 e 100000.')
      expect(primeiroErroHabito(erros)).toBe('Informe uma meta entre 1 e 100000.')
    })

    it('rejeita unidade em branco ou com mais de 30 caracteres', () => {
      expect(validarHabitoForm({ ...metrica, unidade: '   ' }).unidade).toMatch(/unidade/i)
      expect(validarHabitoForm({ ...metrica, unidade: 'x'.repeat(31) }).unidade).toMatch(/30/)
    })

    it('ignora a duração inválida quando é métrica', () => {
      expect(validarHabitoForm({ ...metrica, duracaoMinutos: 7 }).duracaoMinutos).toBeUndefined()
    })
  })
})

describe('atalhos de dias', () => {
  const [todos, uteis, fim] = ATALHOS_DIAS.map((a) => a.dias)

  it('define os três conjuntos esperados', () => {
    expect(todos).toHaveLength(7)
    expect(uteis).toEqual(['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA', 'SEXTA'])
    expect(fim).toEqual(['SABADO', 'DOMINGO'])
  })

  it('compara conjuntos ignorando a ordem', () => {
    expect(mesmoConjuntoDias(['SEXTA', 'SEGUNDA', 'QUARTA', 'TERCA', 'QUINTA'], uteis)).toBe(true)
  })

  it('não considera igual conjunto vazio nem 6 de 7 dias', () => {
    expect(mesmoConjuntoDias([], todos)).toBe(false)
    expect(mesmoConjuntoDias(todos.slice(1), todos)).toBe(false)
    expect(mesmoConjuntoDias(uteis, fim)).toBe(false)
  })

  it('erro de nenhum dia começa com o prefixo e cita os atalhos', () => {
    const erros = validarHabitoForm({ ...HABITO_FORM_VAZIO, titulo: 'x', diasSemana: [] })
    expect(erros.diasSemana).toBe('Selecione pelo menos um dia da semana. Use os atalhos ou os dias.')
    expect(primeiroErroHabito(erros)).toMatch(/^Selecione pelo menos um dia da semana\./)
  })
})

describe('formularioAlterado', () => {
  const base = {
    values: { ...HABITO_FORM_VAZIO, titulo: 'A', diasSemana: ['SEGUNDA', 'TERCA'] as DiaSemana[], lembretesMinutosAntes: [0, 5] },
    tagIds: ['t1', 't2'],
    objetivoIds: ['o1', 'o2'],
  }
  const com = (p: { tagIds?: string[]; objetivoIds?: string[]; values?: Partial<typeof base.values> }) => ({
    ...base,
    ...p,
    values: { ...base.values, ...p.values },
  })

  it('título mudado é alterado', () => {
    expect(formularioAlterado(base, com({ values: { titulo: 'B' } }))).toBe(true)
  })
  it('dia na ordem inversa não é alterado', () => {
    expect(formularioAlterado(base, com({ values: { diasSemana: ['TERCA', 'SEGUNDA'] } }))).toBe(false)
  })
  it('tags em ordem inversa não são alteradas', () => {
    expect(formularioAlterado(base, com({ tagIds: ['t2', 't1'] }))).toBe(false)
  })
  it('adicionar e remover a mesma tag não é alterado', () => {
    expect(formularioAlterado(base, com({ tagIds: ['t2', 't1', 't3'].filter((t) => t !== 't3') }))).toBe(false)
  })
  it('objetivos em outra ordem não são alterados', () => {
    expect(formularioAlterado(base, com({ objetivoIds: ['o2', 'o1'] }))).toBe(false)
  })
  it('dia realmente removido é alterado', () => {
    expect(formularioAlterado(base, com({ values: { diasSemana: ['SEGUNDA'] } }))).toBe(true)
  })
  it('lembrete trocado é alterado', () => {
    expect(formularioAlterado(base, com({ values: { lembretesMinutosAntes: [0, 10] } }))).toBe(true)
  })
  it('tag a mais é alterado', () => {
    expect(formularioAlterado(base, com({ tagIds: ['t1', 't2', 't3'] }))).toBe(true)
  })
})
