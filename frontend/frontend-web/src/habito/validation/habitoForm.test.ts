import { describe, expect, it } from 'vitest'

import type { DiaSemana } from '../../capacidade/api/capacidadeSemanalApi'
import {
  ATALHOS_DIAS,
  errosEmOrdem,
  formularioAlterado,
  HABITO_FORM_VAZIO,
  horaDoLembrete,
  lembretesParaEnvio,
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

describe('horaDoLembrete', () => {
  it('07:00 -> 07:00, 06:55, 06:50', () => {
    expect([0, 5, 10].map((m) => horaDoLembrete('07:00', m))).toEqual([
      { hora: '07:00', diaAnterior: false },
      { hora: '06:55', diaAnterior: false },
      { hora: '06:50', diaAnterior: false },
    ])
  })

  it('00:05 com 10 min cruza a meia-noite para 23:55 do dia anterior', () => {
    expect(horaDoLembrete('00:05', 10)).toEqual({ hora: '23:55', diaAnterior: true })
  })

  it('00:00 na hora não cruza; 5 min antes cruza', () => {
    expect(horaDoLembrete('00:00', 0)).toEqual({ hora: '00:00', diaAnterior: false })
    expect(horaDoLembrete('00:00', 5)).toEqual({ hora: '23:55', diaAnterior: true })
  })

  it('23:59 na hora continua 23:59', () => {
    expect(horaDoLembrete('23:59', 0)).toEqual({ hora: '23:59', diaAnterior: false })
  })
})

describe('lembretesParaEnvio', () => {
  it('sem horário envia lista vazia mesmo com lembretes no estado', () => {
    expect(lembretesParaEnvio({ ...HABITO_FORM_VAZIO, lembretesMinutosAntes: [5] })).toEqual([])
  })

  it('com horário envia ordenado sem alterar o estado', () => {
    const values = { ...HABITO_FORM_VAZIO, horarioPreferencial: '07:00', lembretesMinutosAntes: [10, 0] }
    expect(lembretesParaEnvio(values)).toEqual([0, 10])
    expect(values.lembretesMinutosAntes).toEqual([10, 0])
  })

  it('horário só com espaços conta como sem horário', () => {
    expect(lembretesParaEnvio({ ...HABITO_FORM_VAZIO, horarioPreferencial: ' ', lembretesMinutosAntes: [0] })).toEqual([])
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

describe('errosEmOrdem', () => {
  const valido = { ...HABITO_FORM_VAZIO, titulo: 'Correr', diasSemana: ['SEGUNDA'] as DiaSemana[] }
  const campos = (v: typeof valido) => errosEmOrdem(validarHabitoForm(v)).map((e) => e.campo)

  it('formulário válido devolve lista vazia', () => {
    expect(campos(valido)).toEqual([])
  })
  it('título vazio', () => {
    const [e] = errosEmOrdem(validarHabitoForm({ ...valido, titulo: ' ' }))
    expect(e).toMatchObject({ campo: 'titulo', idControle: 'habito-titulo', rotulo: 'Título', mensagem: 'Informe o título.' })
  })
  it('título acima de 120 caracteres', () => {
    const [e] = errosEmOrdem(validarHabitoForm({ ...valido, titulo: 'a'.repeat(121) }))
    expect(e.mensagem).toBe('O título deve ter no máximo 120 caracteres.')
  })
  it('duração 20 não é múltiplo de 15', () => {
    const [e] = errosEmOrdem(validarHabitoForm({ ...valido, duracaoMinutos: 20 }))
    expect(e).toMatchObject({ campo: 'duracaoMinutos', idControle: 'habito-duracao' })
    expect(e.mensagem).toMatch(/múltiplo de 15/)
  })
  it('duração vazia', () => {
    expect(campos({ ...valido, duracaoMinutos: '' })).toEqual(['duracaoMinutos'])
  })
  it('METRICA sem unidade e meta não valida a duração', () => {
    expect(campos({ ...valido, tipo: 'METRICA', duracaoMinutos: 20 })).toEqual(['unidade', 'metaDiaria'])
  })
  it('nenhum dia aponta para o primeiro atalho', () => {
    const [e] = errosEmOrdem(validarHabitoForm({ ...valido, diasSemana: [] }))
    expect(e).toMatchObject({ campo: 'diasSemana', idControle: 'habito-dias-atalho', rotulo: 'Dias da semana' })
  })
  it('mantém a ordem do formulário com vários erros', () => {
    expect(
      campos({ ...valido, titulo: '', duracaoMinutos: 20, diasSemana: [], horarioPreferencial: 'x' }),
    ).toEqual(['titulo', 'duracaoMinutos', 'diasSemana', 'horarioPreferencial'])
  })
})
