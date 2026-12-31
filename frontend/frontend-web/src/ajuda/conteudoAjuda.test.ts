import { describe, expect, it } from 'vitest'

import {
  AJUDA_SECAO_IDS,
  SECOES_AJUDA,
  ehAjudaSecaoId,
  filtrarSecoesAjuda,
  secaoAjudaPorId,
} from './conteudoAjuda'

describe('conteudoAjuda', () => {
  it('lista as seções obrigatórias com ids únicos e âncoras estáveis', () => {
    expect(SECOES_AJUDA.map((secao) => secao.id)).toEqual([...AJUDA_SECAO_IDS])
    expect(new Set(SECOES_AJUDA.map((secao) => secao.id)).size).toBe(AJUDA_SECAO_IDS.length)
    expect(secaoAjudaPorId('integracoes')?.subtopicos?.map((sub) => sub.id)).toEqual([
      'github',
      'google',
      'slack',
      'notion',
      'ical',
      'mcp',
    ])
  })

  it('filtra por título ignorando acento', () => {
    expect(filtrarSecoesAjuda('habitos').map((secao) => secao.id)).toEqual(['habitos'])
    expect(filtrarSecoesAjuda('Capacidade').map((secao) => secao.id)).toEqual(['capacidade'])
  })

  it('filtra por palavra-chave', () => {
    expect(filtrarSecoesAjuda('pomodoro').some((secao) => secao.id === 'plano')).toBe(true)
  })

  it('consulta vazia ou só espaços devolve todas as seções', () => {
    expect(filtrarSecoesAjuda('')).toHaveLength(SECOES_AJUDA.length)
    expect(filtrarSecoesAjuda('   ')).toHaveLength(SECOES_AJUDA.length)
  })

  it('consulta sem correspondência devolve lista vazia e não altera o catálogo', () => {
    const antes = SECOES_AJUDA.length
    expect(filtrarSecoesAjuda('xyzzy-sem-secao')).toEqual([])
    expect(SECOES_AJUDA).toHaveLength(antes)
  })

  it('seção inexistente não é id válido', () => {
    expect(secaoAjudaPorId('videos')).toBeUndefined()
    expect(ehAjudaSecaoId('videos')).toBe(false)
    expect(ehAjudaSecaoId('capacidade')).toBe(true)
  })

  it('capacidade explica o limite do plano', () => {
    const capacidade = secaoAjudaPorId('capacidade')
    expect(capacidade?.atencao).toMatch(/não é o plano/i)
    expect(capacidade?.atencao).toMatch(/limita o que o plano consegue encaixar/i)
  })

  it('plano e perfil dizem que XP usa só o tempo de foco', () => {
    expect(secaoAjudaPorId('plano')?.atencao).toMatch(/só o tempo de foco/i)
    expect(secaoAjudaPorId('perfil')?.atencao).toMatch(/tempo de foco/i)
  })

  it('plano explica que cada bloco mostra o motivo', () => {
    expect(secaoAjudaPorId('plano')?.comoUsar.join(' ')).toMatch(/motivo/i)
  })

  it('cada seção tem o que é, 3 a 5 dicas e recorte contextual com 2 ou 3 bullets', () => {
    for (const secao of SECOES_AJUDA) {
      expect(secao.oQueE.length).toBeGreaterThan(20)
      expect(secao.comoUsar.length).toBeGreaterThanOrEqual(3)
      expect(secao.comoUsar.length).toBeLessThanOrEqual(5)
      expect(secao.contextual.dicas.length).toBeGreaterThanOrEqual(2)
      expect(secao.contextual.dicas.length).toBeLessThanOrEqual(3)
    }
  })

  it('histórico explica o que é semana cumprida e é encontrado por marcos', () => {
    const texto = JSON.stringify(secaoAjudaPorId('historico'))
    expect(texto).toMatch(/semana cumprida/i)
    expect(texto).toMatch(/80%/)
    expect(texto).toMatch(/3 dias/)
    expect(filtrarSecoesAjuda('marcos').some((secao) => secao.id === 'historico')).toBe(true)
  })

  it('deveExplicarModoFocoQuandoSecaoPlano', () => {
    expect(JSON.stringify(secaoAjudaPorId('plano'))).toMatch(/modo foco/i)
  })

  it('a seção do módulo se chama "Metas" e o texto visível não usa "objetivo"', () => {
    const secao = secaoAjudaPorId('objetivos')
    expect(secao?.titulo).toBe('Metas')
    const { id: _id, palavrasChave: _chaves, ...visivel } = secao!
    expect(JSON.stringify(visivel)).not.toMatch(/objetivo/i)
  })

  it('buscar pelo nome antigo "objetivo" ainda acha a seção Metas', () => {
    expect(filtrarSecoesAjuda('objetivo').map((secao) => secao.titulo)).toContain('Metas')
  })
})

describe('seção Metas: período e alvo', () => {
  const texto = () => JSON.stringify(secaoAjudaPorId('objetivos'))

  it('explica o início e o que "Começa em" significa', () => {
    expect(texto()).toMatch(/início/i)
    expect(texto()).toMatch(/Começa em/)
  })

  it('explica o filtro por ano e o "Sem data"', () => {
    expect(texto()).toMatch(/filtro por ano/i)
    expect(texto()).toMatch(/Sem data/)
  })

  it('explica o alvo e os lançamentos', () => {
    expect(texto()).toMatch(/alvo/i)
    expect(texto()).toMatch(/lanç/i)
    expect(texto()).toMatch(/não conclui/i)
  })

  it('explica o alvo somado de um hábito', () => {
    expect(texto()).toMatch(/somar de um hábito/i)
  })

  it('explica o ritmo e o "cumprido até hoje"', () => {
    expect(texto()).toMatch(/No ritmo/)
    expect(texto()).toMatch(/Atrasada/)
    expect(texto()).toMatch(/até hoje/)
  })

  it('é encontrada ao buscar por "alvo" e por "ano"', () => {
    for (const termo of ['alvo', 'lançamento', 'ano']) {
      expect(filtrarSecoesAjuda(termo).some((secao) => secao.id === 'objetivos')).toBe(true)
    }
  })

  it('explica o planejamento do ano em três passos', () => {
    expect(texto()).toMatch(/Planejar o ano/)
    expect(texto()).toMatch(/três passos/i)
    expect(texto()).toMatch(/se uma falhar, nenhuma é criada/)
    expect(filtrarSecoesAjuda('planejar o ano').some((secao) => secao.id === 'objetivos')).toBe(true)
  })
})
