import { describe, expect, it } from 'vitest'

import { HABITO_FORM_VAZIO } from '../../habito/validation/habitoForm'
import {
  anoPadrao,
  estadoInicial,
  mesBloqueado,
  metasPreenchidas,
  montarLote,
  periodoDatas,
  planejamentoReducer,
  somarMarcado,
  textoPeriodo,
  validarPlanejamento,
  type AcaoPlanejamento,
  type EstadoPlanejamento,
} from './planejamento'

const HOJE = '2026-12-31'

function aplicar(estado: EstadoPlanejamento, ...acoes: AcaoPlanejamento[]): EstadoPlanejamento {
  return acoes.reduce(planejamentoReducer, estado)
}

function comMetas(...titulos: string[]): EstadoPlanejamento {
  let estado = estadoInicial(HOJE, 'm1')
  titulos.forEach((titulo, i) => {
    if (i > 0) estado = aplicar(estado, { tipo: 'adicionar', id: `m${i + 1}` })
    estado = aplicar(estado, { tipo: 'alterar', id: `m${i + 1}`, campos: { titulo } })
  })
  return estado
}

describe('anoPadrao', () => {
  it.each([
    ['2027-10-31', 2027],
    ['2027-11-01', 2028],
    ['2026-12-31', 2027],
    ['2027-01-02', 2027],
  ])('em %s começa no ano %d', (hoje, ano) => {
    expect(anoPadrao(hoje)).toBe(ano)
  })
})

describe('planejamentoReducer', () => {
  it('remover uma linha mantém o período e o hábito das outras', () => {
    const estado = aplicar(
      comMetas('A', 'B', 'C'),
      { tipo: 'marcarMes', id: 'm3', mes: 3 },
      { tipo: 'habito', id: 'm3', habito: { tipo: 'EXISTENTE', habitoId: 'h1', unidade: null } },
      { tipo: 'remover', id: 'm2' },
    )

    expect(estado.metas.map((m) => m.titulo)).toEqual(['A', 'C'])
    expect(estado.metas[1].periodo).toEqual({ tipo: 'MESES', inicio: 3, fim: null })
    expect(estado.metas[1].habito).toMatchObject({ habitoId: 'h1' })
  })

  it('renomear e trocar o ano não mexem no id, período nem hábito', () => {
    const antes = aplicar(comMetas('A'), { tipo: 'marcarMes', id: 'm1', mes: 5 })
    const depois = aplicar(antes, { tipo: 'alterar', id: 'm1', campos: { titulo: 'Z' } }, { tipo: 'ano', ano: 2028 })

    expect(depois.ano).toBe(2028)
    expect(depois.metas[0]).toEqual({ ...antes.metas[0], titulo: 'Z' })
  })

  it('não passa de 20 metas', () => {
    let estado = estadoInicial(HOJE, 'm1')
    for (let i = 2; i <= 21; i++) estado = aplicar(estado, { tipo: 'adicionar', id: `m${i}` })

    expect(estado.metas).toHaveLength(20)
  })

  it('insere logo depois da linha indicada', () => {
    const estado = aplicar(comMetas('A', 'B'), { tipo: 'adicionar', id: 'm3', depoisDe: 'm1' })

    expect(estado.metas.map((m) => m.id)).toEqual(['m1', 'm3', 'm2'])
  })

  it('remover a última linha deixa uma vazia', () => {
    const estado = aplicar(comMetas('A'), { tipo: 'remover', id: 'm1' })

    expect(estado.metas).toHaveLength(1)
    expect(metasPreenchidas(estado)).toEqual([])
  })

  it('marca início, fim (em qualquer ordem) e recomeça no terceiro', () => {
    const marcar = (mes: number): AcaoPlanejamento => ({ tipo: 'marcarMes', id: 'm1', mes })

    expect(aplicar(comMetas('A'), marcar(8), marcar(3)).metas[0].periodo).toEqual({ tipo: 'MESES', inicio: 3, fim: 8 })
    expect(aplicar(comMetas('A'), marcar(3), marcar(8), marcar(5)).metas[0].periodo).toEqual({
      tipo: 'MESES',
      inicio: 5,
      fim: null,
    })
  })

  it('sem período marca e desmarca voltando ao ano inteiro', () => {
    const sem = aplicar(comMetas('A'), { tipo: 'semPeriodo', id: 'm1', sem: true })
    expect(sem.metas[0].periodo).toEqual({ tipo: 'SEM' })
    expect(aplicar(sem, { tipo: 'semPeriodo', id: 'm1', sem: false }).metas[0].periodo).toEqual({ tipo: 'ANO' })
  })
})

describe('período', () => {
  it('fevereiro de ano bissexto termina no dia 29', () => {
    expect(periodoDatas({ tipo: 'MESES', inicio: 2, fim: 2 }, 2028)).toEqual({
      inicio: '2028-02-01',
      prazo: '2028-02-29',
    })
  })

  it('ano inteiro e sem período', () => {
    expect(periodoDatas({ tipo: 'ANO' }, 2027)).toEqual({ inicio: '2027-01-01', prazo: '2027-12-31' })
    expect(periodoDatas({ tipo: 'SEM' }, 2027)).toEqual({ inicio: null, prazo: null })
  })

  it('escreve o período em texto', () => {
    expect(textoPeriodo({ tipo: 'MESES', inicio: 3, fim: 8 }, 2027)).toBe('De março a agosto de 2027')
    expect(textoPeriodo({ tipo: 'MESES', inicio: 2, fim: 2 }, 2028)).toBe('Fevereiro de 2028')
    expect(textoPeriodo({ tipo: 'ANO' }, 2027)).toBe('Ano inteiro de 2027')
    expect(textoPeriodo({ tipo: 'SEM' }, 2027)).toBe('Sem período')
  })

  it('só bloqueia como fim os meses já encerrados', () => {
    const escolhendoFim = { tipo: 'MESES' as const, inicio: 1, fim: null }

    expect(mesBloqueado(escolhendoFim, 4, 2027, '2027-05-15')).toBe(true)
    expect(mesBloqueado(escolhendoFim, 5, 2027, '2027-05-15')).toBe(false)
    expect(mesBloqueado({ tipo: 'ANO' }, 1, 2027, '2027-05-15')).toBe(false)
    expect(mesBloqueado(escolhendoFim, 4, 2028, '2027-05-15')).toBe(false)
  })
})

describe('somar do hábito', () => {
  const com = (unidade: string | null) =>
    aplicar(
      comMetas('A'),
      { tipo: 'alterar', id: 'm1', campos: { alvoValor: '500', alvoUnidade: 'km' } },
      { tipo: 'habito', id: 'm1', habito: { tipo: 'EXISTENTE', habitoId: 'h1', unidade } },
    ).metas[0]

  it('vem marcado com unidades iguais e desmarcado com diferentes ou hábito de tempo', () => {
    expect(somarMarcado(com(' KM '))).toBe(true)
    expect(somarMarcado(com('páginas'))).toBe(false)
    expect(somarMarcado(com(null))).toBe(false)
  })

  it('trocar o hábito volta à sugestão automática', () => {
    let estado = aplicar(
      comMetas('A'),
      { tipo: 'alterar', id: 'm1', campos: { alvoValor: '1', alvoUnidade: 'km' } },
      { tipo: 'habito', id: 'm1', habito: { tipo: 'EXISTENTE', habitoId: 'h1', unidade: 'km' } },
      { tipo: 'somar', id: 'm1', somar: false },
    )
    expect(somarMarcado(estado.metas[0])).toBe(false)

    estado = aplicar(estado, { tipo: 'habito', id: 'm1', habito: { tipo: 'EXISTENTE', habitoId: 'h2', unidade: 'km' } })
    expect(somarMarcado(estado.metas[0])).toBe(true)
  })
})

describe('validarPlanejamento', () => {
  it('pede ao menos uma meta', () => {
    expect(validarPlanejamento(estadoInicial(HOJE, 'm1'), HOJE).geral).toBe('Escreva ao menos uma meta.')
  })

  it('aponta nome, unidade e valor que faltam e ignora linhas vazias', () => {
    let estado = comMetas('', 'B', 'C', '')
    estado = aplicar(
      estado,
      { tipo: 'alterar', id: 'm1', campos: { alvoValor: '12', alvoUnidade: 'livros' } },
      { tipo: 'alterar', id: 'm2', campos: { alvoValor: '12' } },
      { tipo: 'alterar', id: 'm3', campos: { alvoUnidade: 'km' } },
    )

    const erros = validarPlanejamento(estado, HOJE)

    expect(erros.metas.m1.titulo).toBeTruthy()
    expect(erros.metas.m2.alvoUnidade).toBeTruthy()
    expect(erros.metas.m3.alvoValor).toBeTruthy()
    expect(erros.metas.m4).toBeUndefined()
    expect(erros.passo).toBe(1)
  })

  it('recusa mês final que já passou e hábito novo sem dias', () => {
    let estado = aplicar(comMetas('A'), { tipo: 'ano', ano: 2027 }, { tipo: 'marcarMes', id: 'm1', mes: 1 })
    expect(validarPlanejamento(estado, '2027-05-15')).toMatchObject({ passo: 2 })

    estado = aplicar(comMetas('A'), {
      tipo: 'habito',
      id: 'm1',
      habito: { tipo: 'NOVO', form: { ...HABITO_FORM_VAZIO, titulo: 'Correr' } },
    })
    const erros = validarPlanejamento(estado, HOJE)
    expect(erros.passo).toBe(3)
    expect(erros.metas.m1.habito?.diasSemana).toBeTruthy()
  })

  it('recusa hábito existente não escolhido', () => {
    const estado = aplicar(comMetas('A'), {
      tipo: 'habito',
      id: 'm1',
      habito: { tipo: 'EXISTENTE', habitoId: '', unidade: null },
    })

    expect(validarPlanejamento(estado, HOJE).metas.m1.habitoEscolha).toBeTruthy()
  })
})

describe('montarLote', () => {
  it('manda o ano inteiro por padrão, sem hábito e sem as linhas vazias', () => {
    expect(montarLote(comMetas('Ler', ''))).toEqual({
      metas: [{ id: 'm1', titulo: 'Ler', inicio: '2027-01-01', prazo: '2027-12-31' }],
    })
  })

  it('manda alvo à mão, hábito existente, hábito novo como fonte e meta sem período', () => {
    const estado = aplicar(
      comMetas('Ler', 'Correr'),
      { tipo: 'alterar', id: 'm1', campos: { alvoValor: '12', alvoUnidade: ' livros ' } },
      { tipo: 'habito', id: 'm1', habito: { tipo: 'EXISTENTE', habitoId: 'h1', unidade: 'páginas' } },
      { tipo: 'semPeriodo', id: 'm1', sem: true },
      { tipo: 'alterar', id: 'm2', campos: { alvoValor: '500', alvoUnidade: 'km' } },
      {
        tipo: 'habito',
        id: 'm2',
        habito: {
          tipo: 'NOVO',
          form: {
            ...HABITO_FORM_VAZIO,
            titulo: ' Correr ',
            tipo: 'METRICA',
            unidade: 'km',
            metaDiaria: 5,
            diasSemana: ['SEGUNDA'],
          },
        },
      },
    )

    expect(montarLote(estado).metas).toEqual([
      {
        id: 'm1',
        titulo: 'Ler',
        inicio: null,
        prazo: null,
        alvo: { valor: 12, unidade: 'livros', somarDoHabito: false },
        habitoId: 'h1',
      },
      {
        id: 'm2',
        titulo: 'Correr',
        inicio: '2027-01-01',
        prazo: '2027-12-31',
        alvo: { valor: 500, somarDoHabito: true },
        habitoNovo: { titulo: 'Correr', tipo: 'METRICA', unidade: 'km', metaDiaria: 5, diasSemana: ['SEGUNDA'] },
      },
    ])
  })
})
