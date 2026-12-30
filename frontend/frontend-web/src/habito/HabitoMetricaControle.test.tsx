import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { ToastProvider } from '../feedback/ToastProvider'
import { dataHojeIso } from '../planner/data'
import * as xpContext from '../xp/XpProgressContext'
import * as habitoApi from './api/habitoApi'
import type { MetricaDia } from './api/habitoApi'
import { HabitoMetricaControle } from './HabitoMetricaControle'

vi.mock('./api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/habitoApi')>()
  return {
    ...actual,
    lancarMetrica: vi.fn(),
    definirValorMetrica: vi.fn(),
  }
})

vi.spyOn(xpContext, 'useXpProgress').mockReturnValue({
  progresso: null,
  nomeUsuario: null,
  aplicarProgresso: vi.fn(),
})

const hoje = dataHojeIso()

const ler = {
  id: 'h-m',
  titulo: 'Ler',
  unidade: 'páginas',
  metaDiaria: 20,
  valor: 12,
  xpDoDia: 6,
  streakAtual: 3,
}

function resposta(valor: number, xpDoDia: number, streakAtual = 3): MetricaDia {
  return {
    habitoId: 'h-m',
    data: hoje,
    valor,
    metaDia: 20,
    estado: valor >= 20 ? 'COMPLETO' : valor > 0 ? 'PARCIAL' : 'VAZIO',
    superou: valor > 20,
    xpDoDia,
    xpAnterior: 0,
    streakAtual,
    melhorStreak: streakAtual,
    progresso: { xpTotal: xpDoDia, nivel: 1, xpNoNivel: xpDoDia, xpParaProximoNivel: 100 },
  }
}

function renderControle(
  extra: Partial<typeof ler> & { bloqueado?: boolean } = {},
  onAtualizado = vi.fn(),
) {
  const { bloqueado, ...habito } = extra
  const view = render(
    <ToastProvider>
      <HabitoMetricaControle
        habito={{ ...ler, ...habito }}
        data={hoje}
        bloqueado={bloqueado}
        onAtualizado={onAtualizado}
      />
    </ToastProvider>,
  )
  return {
    ...view,
    rerenderControle(proximo: Partial<typeof ler>) {
      view.rerender(
        <ToastProvider>
          <HabitoMetricaControle
            habito={{ ...ler, ...habito, ...proximo }}
            data={hoje}
            bloqueado={bloqueado}
            onAtualizado={onAtualizado}
          />
        </ToastProvider>,
      )
    },
  }
}

describe('HabitoMetricaControle', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.lancarMetrica).mockReset()
    vi.mocked(habitoApi.definirValorMetrica).mockReset()
  })

  it('mostra valor/meta, XP, barra e −1/+1/+5 sem selo repetido', () => {
    renderControle()

    expect(screen.getByRole('group', { name: 'Progresso de hoje de Ler' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /valor de hoje: 12\/20 páginas/i })).toBeInTheDocument()
    expect(screen.getByText('+6 XP')).toBeInTheDocument()
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '60')
    expect(screen.getByRole('progressbar')).toHaveAttribute(
      'aria-valuetext',
      '60%, 12 de 20 páginas',
    )
    expect(screen.queryByText('Parcial')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Desfazer 1 de Ler' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Adicionar 1 a Ler' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Adicionar 5 a Ler' })).toBeEnabled()
  })

  it('+5 atualiza na hora e envia delta 5', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(17, 9))
    const user = userEvent.setup()
    const onAtualizado = vi.fn()
    renderControle({}, onAtualizado)

    await user.click(screen.getByRole('button', { name: 'Adicionar 5 a Ler' }))

    expect(habitoApi.lancarMetrica).toHaveBeenCalledWith('h-m', 5)
    expect(await screen.findByRole('button', { name: /17\/20 páginas/ })).toBeInTheDocument()
    await waitFor(() => expect(onAtualizado).toHaveBeenCalledWith(resposta(17, 9)))
  })

  it('bloqueado mostra —/N, desabilita controles e nunca mostra 0', () => {
    renderControle({ valor: 0, bloqueado: true })

    expect(screen.getByRole('button', { name: 'Valor de hoje de Ler indisponível' })).toHaveTextContent(
      '—/20 páginas',
    )
    expect(screen.getByRole('button', { name: 'Valor de hoje de Ler indisponível' })).toBeDisabled()
    expect(screen.queryByText('0/20 páginas')).not.toBeInTheDocument()
    expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Desfazer 1 de Ler' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Adicionar 1 a Ler' })).toBeDisabled()
    expect(screen.getByRole('group', { name: 'Progresso de hoje de Ler' })).toHaveAttribute(
      'aria-disabled',
      'true',
    )
  })

  it.each([
    ['500', new ApiError(500, 'Erro interno')],
    ['timeout', new Error('Tempo esgotado')],
    ['HTML do proxy', new ApiError(200, 'Resposta HTML da SPA em vez de JSON')],
  ])('reverte e anuncia a falha (%s)', async (_n, erro) => {
    vi.mocked(habitoApi.lancarMetrica).mockRejectedValue(erro)
    const user = userEvent.setup()
    renderControle()

    await user.click(screen.getByRole('button', { name: 'Adicionar 1 a Ler' }))

    expect(await screen.findByText(erro.message)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /12\/20 páginas/ })).toBeInTheDocument()
    expect(
      await screen.findByText('Ler: não foi possível registrar. Valor de volta a 12 de 20 páginas.'),
    ).toBeInTheDocument()
  })

  it('Esc no valor exato fecha sem alterar e devolve o foco', async () => {
    const user = userEvent.setup()
    renderControle()

    await user.click(screen.getByRole('button', { name: /valor de hoje: 12\/20 páginas/i }))
    await user.keyboard('{Escape}')

    expect(screen.getByRole('button', { name: /12\/20 páginas/ })).toHaveFocus()
    expect(habitoApi.definirValorMetrica).not.toHaveBeenCalled()
  })

  it('valor inválido mantém o foco no campo e não chama a API', async () => {
    const user = userEvent.setup()
    renderControle()

    await user.click(screen.getByRole('button', { name: /valor de hoje: 12\/20 páginas/i }))
    const campo = screen.getByLabelText(/valor de hoje de ler/i)
    await user.clear(campo)
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(screen.getByText('Informe um número a partir de 0.')).toBeInTheDocument()
    expect(campo).toHaveFocus()
    expect(campo).toHaveAttribute('aria-invalid', 'true')
    expect(habitoApi.definirValorMetrica).not.toHaveBeenCalled()
  })

  it('−1 em 1 desabilita o botão e move o foco para +1', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(0, 0, 2))
    const user = userEvent.setup()
    renderControle({ valor: 1, xpDoDia: 1 })

    await user.click(screen.getByRole('button', { name: 'Desfazer 1 de Ler' }))

    expect(screen.getByRole('button', { name: 'Desfazer 1 de Ler' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Adicionar 1 a Ler' })).toHaveFocus()
  })

  it('três toques rápidos anunciam uma vez o valor final', async () => {
    vi.mocked(habitoApi.lancarMetrica)
      .mockResolvedValueOnce(resposta(1, 1))
      .mockResolvedValueOnce(resposta(2, 1))
      .mockResolvedValueOnce(resposta(3, 2))
    const user = userEvent.setup()
    renderControle({ valor: 0, xpDoDia: 0 })
    const mais = screen.getByRole('button', { name: 'Adicionar 1 a Ler' })

    await user.click(mais)
    await user.click(mais)
    await user.click(mais)

    expect(await screen.findByText('Ler: 3 de 20 páginas. Parcial. 2 XP hoje.')).toBeInTheDocument()
  })

  it('−1 sem zerar e depois valor exato 0 devolve o foco ao botão do valor', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(2, 1))
    vi.mocked(habitoApi.definirValorMetrica).mockResolvedValue(resposta(0, 0, 2))
    const user = userEvent.setup()
    renderControle({ valor: 3, xpDoDia: 2 })

    await user.click(screen.getByRole('button', { name: 'Desfazer 1 de Ler' }))
    expect(await screen.findByRole('button', { name: /2\/20 páginas/ })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /valor de hoje: 2\/20 páginas/i }))
    const campo = screen.getByLabelText(/valor de hoje de ler/i)
    await user.clear(campo)
    await user.type(campo, '0')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(await screen.findByRole('button', { name: /0\/20 páginas/ })).toHaveFocus()
    expect(screen.getByRole('button', { name: 'Adicionar 1 a Ler' })).not.toHaveFocus()
  })

  it('reversão de −1 que não zerou não rouba o foco', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockRejectedValue(new ApiError(500, 'Erro interno'))
    const user = userEvent.setup()
    renderControle({ valor: 3, xpDoDia: 2 })
    const menos = screen.getByRole('button', { name: 'Desfazer 1 de Ler' })

    await user.click(menos)

    expect(await screen.findByText('Erro interno')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /3\/20 páginas/ })).toBeInTheDocument()
    expect(menos).toHaveFocus()
    expect(screen.getByRole('button', { name: 'Adicionar 1 a Ler' })).not.toHaveFocus()
  })

  it('refetch que zera o valor não rouba o foco depois de um −1 anterior', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue(resposta(2, 1))
    const user = userEvent.setup()
    const { rerenderControle } = renderControle({ valor: 3, xpDoDia: 2 })
    const mais = screen.getByRole('button', { name: 'Adicionar 1 a Ler' })

    await user.click(screen.getByRole('button', { name: 'Desfazer 1 de Ler' }))
    expect(await screen.findByRole('button', { name: /2\/20 páginas/ })).toBeInTheDocument()
    const valorBtn = screen.getByRole('button', { name: /valor de hoje: 2\/20 páginas/i })
    valorBtn.focus()

    rerenderControle({ valor: 0, xpDoDia: 0 })

    expect(await screen.findByRole('button', { name: /0\/20 páginas/ })).toBeInTheDocument()
    expect(valorBtn).toHaveFocus()
    expect(mais).not.toHaveFocus()
  })

  it('reversão de −1 que tinha zerado devolve o foco ao −1', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockRejectedValue(new ApiError(500, 'Erro interno'))
    const user = userEvent.setup()
    renderControle({ valor: 1, xpDoDia: 1 })

    await user.click(screen.getByRole('button', { name: 'Desfazer 1 de Ler' }))

    expect(await screen.findByText('Erro interno')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /1\/20 páginas/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Desfazer 1 de Ler' })).toHaveFocus()
  })

  it('fila com falha no meio e sucesso no último anuncia o resultado final', async () => {
    vi.mocked(habitoApi.lancarMetrica)
      .mockRejectedValueOnce(new ApiError(500, 'Erro interno'))
      .mockResolvedValueOnce(resposta(13, 7))
    const user = userEvent.setup()
    renderControle()
    const mais = screen.getByRole('button', { name: 'Adicionar 1 a Ler' })

    await user.click(mais)
    await user.click(mais)

    expect(await screen.findByText('Erro interno')).toBeInTheDocument()
    expect(await screen.findByText('Ler: 13 de 20 páginas. Parcial. 7 XP hoje.')).toBeInTheDocument()
    expect(
      screen.queryByText('Ler: não foi possível registrar. Valor de volta a 12 de 20 páginas.'),
    ).not.toBeInTheDocument()
  })

  it('valor exato válido chama PUT e Cancelar devolve o foco', async () => {
    vi.mocked(habitoApi.definirValorMetrica).mockResolvedValue(resposta(25, 10))
    const user = userEvent.setup()
    renderControle()

    await user.click(screen.getByRole('button', { name: /valor de hoje: 12\/20 páginas/i }))
    await user.click(screen.getByRole('button', { name: /^cancelar$/i }))
    expect(screen.getByRole('button', { name: /12\/20 páginas/ })).toHaveFocus()

    await user.click(screen.getByRole('button', { name: /valor de hoje: 12\/20 páginas/i }))
    const campo = screen.getByLabelText(/valor de hoje de ler/i)
    await user.clear(campo)
    await user.type(campo, '25')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(habitoApi.definirValorMetrica).toHaveBeenCalledWith('h-m', 25)
    expect(await screen.findByRole('button', { name: /25\/20 páginas/ })).toBeInTheDocument()
  })
})
