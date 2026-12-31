import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { consultarSemanasCumpridas, type MarcoResponse } from './api/marcoApi'
import type { Carga } from './useCarga'
import { VisaoMarcos } from './VisaoMarcos'

vi.mock('./api/marcoApi', () => ({ consultarSemanasCumpridas: vi.fn() }))

const MARCO: MarcoResponse = {
  tipo: 'HORAS_OBJETIVO',
  limite: 50,
  alcancadoEm: '2026-12-23',
  objetivoId: 'o-1',
  objetivoTitulo: 'Inglês B2',
}
const SEMANAS = { total: 1, semanas: [{ inicio: '2026-12-21', cumprida: true }] }

function montar(inicial: Carga<MarcoResponse[]>, focarTitulo?: boolean) {
  const onTentarDeNovo = vi.fn()
  const visao = (marcos: Carga<MarcoResponse[]>) => (
    <VisaoMarcos marcos={marcos} onTentarDeNovo={onTentarDeNovo} focarTitulo={focarTitulo} />
  )
  const { rerender } = render(visao(inicial))
  return { onTentarDeNovo, mudar: (marcos: Carga<MarcoResponse[]>) => rerender(visao(marcos)) }
}

function secaoLista() {
  return screen.getByRole('region', { name: 'Marcos' })
}

function secaoSemanas() {
  return screen.getByRole('region', { name: /semanas? cumpridas?/i })
}

describe('VisaoMarcos', () => {
  beforeEach(() => {
    vi.mocked(consultarSemanasCumpridas).mockReset()
    vi.mocked(consultarSemanasCumpridas).mockResolvedValue(SEMANAS)
  })

  it('mostra o total, a faixa e a lista', async () => {
    montar({ tipo: 'pronto', dados: [MARCO] })

    expect(await screen.findByRole('heading', { name: '1 semana cumprida' })).toBeInTheDocument()
    expect(within(secaoSemanas()).getByRole('table', { name: 'Últimas semanas' })).toBeInTheDocument()
    expect(within(secaoLista()).getByRole('listitem')).toHaveTextContent('50h em Inglês B2')
  })

  it('sem marcos explica a regra no lugar da lista', async () => {
    montar({ tipo: 'pronto', dados: [] })
    await screen.findByRole('table')

    expect(secaoLista()).toHaveTextContent(/80% dos minutos do plano aprovado.*3 dias/)
    expect(secaoLista()).toHaveTextContent(/horas concluídas em cada meta também viram marcos/i)
    expect(within(secaoLista()).queryByRole('list')).not.toBeInTheDocument()
  })

  it('lista carregando mostra o esqueleto, sem explicação, e a faixa aparece', async () => {
    montar({ tipo: 'carregando' })

    expect(await screen.findByRole('table')).toBeInTheDocument()
    expect(within(secaoLista()).getByRole('status')).toHaveTextContent('Carregando')
    expect(secaoLista()).not.toHaveTextContent('80%')
  })

  it('semanas carregando mostram o esqueleto, sem total, e a lista aparece', () => {
    vi.mocked(consultarSemanasCumpridas).mockReturnValue(new Promise(() => {}))
    montar({ tipo: 'pronto', dados: [MARCO] })

    expect(screen.getByRole('heading', { name: 'Semanas cumpridas' })).toBeInTheDocument()
    expect(within(secaoSemanas()).getByRole('status')).toHaveTextContent('Carregando')
    expect(within(secaoLista()).getByRole('listitem')).toBeInTheDocument()
  })

  it('tentar de novo da lista não recarrega as semanas e mantém o foco na seção', async () => {
    const { onTentarDeNovo, mudar } = montar({ tipo: 'erro', mensagem: 'Marcos fora.' })
    await screen.findByRole('table')

    await userEvent.click(within(secaoLista()).getByRole('button', { name: 'Tentar de novo' }))
    mudar({ tipo: 'carregando', repetindo: true })

    expect(onTentarDeNovo).toHaveBeenCalledOnce()
    expect(consultarSemanasCumpridas).toHaveBeenCalledTimes(1)
    expect(within(secaoLista()).getByRole('status')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Marcos' })).toHaveFocus()

    mudar({ tipo: 'pronto', dados: [MARCO] })
    expect(within(secaoLista()).getByRole('listitem')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Marcos' })).toHaveFocus()
  })

  it('tentar de novo das semanas recupera a faixa, com o foco no título dela', async () => {
    vi.mocked(consultarSemanasCumpridas).mockRejectedValueOnce(new Error('Semanas fora.'))
    const { onTentarDeNovo } = montar({ tipo: 'pronto', dados: [MARCO] })

    await userEvent.click(await screen.findByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('table')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '1 semana cumprida' })).toHaveFocus()
    expect(onTentarDeNovo).not.toHaveBeenCalled()
  })

  it('com as duas cargas falhando, cada seção mostra o próprio erro', async () => {
    vi.mocked(consultarSemanasCumpridas).mockRejectedValue(new Error('Semanas fora.'))
    montar({ tipo: 'erro', mensagem: 'Marcos fora.' })

    expect(await within(secaoSemanas()).findByRole('alert')).toHaveTextContent('Semanas fora.')
    expect(within(secaoLista()).getByRole('alert')).toHaveTextContent('Marcos fora.')
    expect(screen.getAllByRole('button', { name: 'Tentar de novo' })).toHaveLength(2)
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  it('só leva o foco ao título quando pedido', async () => {
    montar({ tipo: 'pronto', dados: [MARCO] })
    await screen.findByRole('table')

    expect(document.body).toHaveFocus()
  })

  it('o foco pedido continua no título depois que o total chega', async () => {
    montar({ tipo: 'pronto', dados: [MARCO] }, true)
    expect(screen.getByRole('heading', { name: 'Semanas cumpridas' })).toHaveFocus()

    expect(await screen.findByRole('heading', { name: '1 semana cumprida' })).toHaveFocus()
  })
})
