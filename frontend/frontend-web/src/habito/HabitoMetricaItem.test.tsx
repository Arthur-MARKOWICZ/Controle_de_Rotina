import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { ToastProvider } from '../feedback/ToastProvider'
import { dataHojeIso } from '../planner/data'
import * as xpContext from '../xp/XpProgressContext'
import * as habitoApi from './api/habitoApi'
import type { HabitoDoDia, MetricaDia } from './api/habitoApi'
import { HabitoDoDiaLista } from './HabitoDoDiaLista'

vi.mock('./api/habitoApi', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/habitoApi')>()
  return {
    ...actual,
    lancarMetrica: vi.fn(),
    definirValorMetrica: vi.fn(),
    listarHabitosDoDia: vi.fn(),
    iniciarHabitoAvulso: vi.fn(),
    concluirHabitoDireto: vi.fn(),
  }
})

const aplicarProgresso = vi.fn()
vi.spyOn(xpContext, 'useXpProgress').mockReturnValue({
  progresso: null,
  nomeUsuario: null,
  aplicarProgresso,
})

const hoje = dataHojeIso()

const ler: HabitoDoDia = {
  id: 'h-m',
  titulo: 'Ler',
  tipo: 'METRICA',
  duracaoMinutos: null,
  unidade: 'págs',
  metaDiaria: 20,
  valor: 12,
  estado: 'PARCIAL',
  superou: false,
  xpDoDia: 6,
  horarioPreferencial: null,
  streakAtual: 1,
  cumprido: true,
  noPlanoAprovado: false,
  execucaoAvulsa: null,
  execucaoNoPlano: null,
}

function resposta(valor: number, xpDoDia: number): MetricaDia {
  return {
    habitoId: 'h-m',
    data: hoje,
    valor,
    metaDia: 20,
    estado: valor >= 20 ? 'COMPLETO' : valor > 0 ? 'PARCIAL' : 'VAZIO',
    superou: valor > 20,
    xpDoDia,
    xpAnterior: 0,
    streakAtual: 1,
    melhorStreak: 1,
    progresso: { xpTotal: xpDoDia, nivel: 1, xpNoNivel: xpDoDia, xpParaProximoNivel: 100 },
  }
}

function renderLista(habitos: HabitoDoDia[], data = hoje) {
  return render(
    <ToastProvider>
      <MemoryRouter>
        <HabitoDoDiaLista habitos={habitos} data={data} onAtualizado={vi.fn()} />
      </MemoryRouter>
    </ToastProvider>,
  )
}

describe('HabitoMetricaItem', () => {
  beforeEach(() => {
    vi.mocked(habitoApi.lancarMetrica).mockReset()
    vi.mocked(habitoApi.definirValorMetrica).mockReset()
    aplicarProgresso.mockReset()
  })

  it('mostra valor/meta, parcial, XP e barra a 60% sem Iniciar/Concluir', () => {
    renderLista([ler])

    expect(screen.getByRole('button', { name: /valor de hoje: 12\/20 págs/i })).toBeInTheDocument()
    expect(screen.getByText('Parcial')).toBeInTheDocument()
    expect(screen.getByText('+6 XP')).toBeInTheDocument()
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '60')
    expect(screen.queryByRole('button', { name: /iniciar/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /concluir/i })).not.toBeInTheDocument()
  })

  it('+5 atualiza na hora, envia delta 5 e adota o XP e o progresso do servidor', async () => {
    let resolver: (m: MetricaDia) => void = () => {}
    vi.mocked(habitoApi.lancarMetrica).mockReturnValue(new Promise((r) => (resolver = r)))
    const user = userEvent.setup()
    renderLista([ler])

    await user.click(screen.getByRole('button', { name: /adicionar 5 a ler/i }))

    expect(screen.getByRole('button', { name: /17\/20 págs/ })).toBeInTheDocument()
    expect(habitoApi.lancarMetrica).toHaveBeenCalledWith('h-m', 5)
    await act(async () => resolver(resposta(17, 9)))
    expect(screen.getByText('+9 XP')).toBeInTheDocument()
    expect(aplicarProgresso).toHaveBeenCalledWith(resposta(17, 9).progresso)
  })

  it('atualiza a sequência do card com a resposta do lançamento (0 → 1 no primeiro toque)', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockResolvedValue({
      ...resposta(1, 1),
      streakAtual: 1,
    })
    const user = userEvent.setup()
    renderLista([{ ...ler, valor: 0, estado: 'VAZIO', xpDoDia: 0, streakAtual: 0, cumprido: false }])
    expect(screen.getByText(/streak 0/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /adicionar 1 a ler/i }))

    expect(await screen.findByText(/streak 1/)).toBeInTheDocument()
  })

  it.each([
    ['500', new ApiError(500, 'Erro interno')],
    ['timeout', new Error('Tempo esgotado')],
    ['HTML do proxy', new ApiError(200, 'Resposta HTML da SPA em vez de JSON')],
  ])('reverte para o valor confirmado e avisa quando falha (%s)', async (_nome, erro) => {
    vi.mocked(habitoApi.lancarMetrica).mockRejectedValue(erro)
    const user = userEvent.setup()
    renderLista([ler])

    await user.click(screen.getByRole('button', { name: /adicionar 1 a ler/i }))

    expect(await screen.findByText(erro.message)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /12\/20 págs/ })).toBeInTheDocument()
    expect(screen.getByText('+6 XP')).toBeInTheDocument()
    expect(aplicarProgresso).not.toHaveBeenCalled()
  })

  it('desabilita −1 em 0 e não faz chamada', async () => {
    const user = userEvent.setup()
    renderLista([{ ...ler, valor: 0, xpDoDia: 0, estado: 'VAZIO' }])

    const desfazer = screen.getByRole('button', { name: /desfazer 1 de ler/i })
    expect(desfazer).toBeDisabled()
    await user.click(desfazer)
    expect(habitoApi.lancarMetrica).not.toHaveBeenCalled()
    expect(screen.queryByText('Parcial')).not.toBeInTheDocument()
    expect(screen.queryByText(/XP/)).not.toBeInTheDocument()
  })

  it('três toques rápidos são enviados em fila e terminam no valor do servidor', async () => {
    const resolvers: Array<(m: MetricaDia) => void> = []
    vi.mocked(habitoApi.lancarMetrica).mockImplementation(
      () => new Promise((r) => resolvers.push(r)),
    )
    const user = userEvent.setup()
    renderLista([ler])
    const mais = screen.getByRole('button', { name: /adicionar 1 a ler/i })

    await user.click(mais)
    await user.click(mais)
    await user.click(mais)

    expect(screen.getByRole('button', { name: /15\/20 págs/ })).toBeInTheDocument()
    // Só uma chamada em voo por vez.
    expect(habitoApi.lancarMetrica).toHaveBeenCalledTimes(1)
    await act(async () => resolvers[0](resposta(13, 6)))
    await waitFor(() => expect(habitoApi.lancarMetrica).toHaveBeenCalledTimes(2))
    await act(async () => resolvers[1](resposta(14, 7)))
    await waitFor(() => expect(habitoApi.lancarMetrica).toHaveBeenCalledTimes(3))
    await act(async () => resolvers[2](resposta(16, 8))) // servidor tinha +1 de outro aparelho
    expect(screen.getByRole('button', { name: /16\/20 págs/ })).toBeInTheDocument()
    expect(screen.getByText('+8 XP')).toBeInTheDocument()
  })

  it('valor exato válido chama PUT e mostra "Superou +5"', async () => {
    vi.mocked(habitoApi.definirValorMetrica).mockResolvedValue(resposta(25, 10))
    const user = userEvent.setup()
    renderLista([ler])

    await user.click(screen.getByRole('button', { name: /valor de hoje: 12\/20 págs/i }))
    const campo = screen.getByLabelText(/valor de hoje de ler/i)
    await user.clear(campo)
    await user.type(campo, '25')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(habitoApi.definirValorMetrica).toHaveBeenCalledWith('h-m', 25)
    expect(await screen.findByText('Superou +5')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /25\/20 págs/ })).toBeInTheDocument()
  })

  it.each([[''], ['-3'], ['abc']])('valor exato %j mostra erro e não chama a API', async (digitado) => {
    const user = userEvent.setup()
    renderLista([ler])

    await user.click(screen.getByRole('button', { name: /valor de hoje: 12\/20 págs/i }))
    const campo = screen.getByLabelText(/valor de hoje de ler/i)
    await user.clear(campo)
    if (digitado) {
      await user.type(campo, digitado)
    }
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(screen.getByText('Informe um número a partir de 0.')).toBeInTheDocument()
    expect(habitoApi.definirValorMetrica).not.toHaveBeenCalled()
  })

  it('XP sobe com +10 e desce ao desfazer, mostrando "Meta batida" no limite', async () => {
    vi.mocked(habitoApi.lancarMetrica)
      .mockResolvedValueOnce(resposta(20, 10))
      .mockResolvedValueOnce(resposta(19, 10))
    const user = userEvent.setup()
    renderLista([{ ...ler, valor: 15, xpDoDia: 8 }])

    await user.click(screen.getByRole('button', { name: /adicionar 5 a ler/i }))
    expect(await screen.findByText('Meta batida')).toBeInTheDocument()
    expect(screen.getByText('+10 XP')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /desfazer 1 de ler/i }))
    expect(await screen.findByText('Parcial')).toBeInTheDocument()
  })

  it('XP cai para o valor otimista ao desfazer (10 → 5)', async () => {
    vi.mocked(habitoApi.lancarMetrica).mockReturnValue(new Promise(() => {}))
    const user = userEvent.setup()
    renderLista([{ ...ler, valor: 20, xpDoDia: 10 }])

    for (let i = 0; i < 10; i += 1) {
      await user.click(screen.getByRole('button', { name: /desfazer 1 de ler/i }))
    }

    expect(screen.getByText('+5 XP')).toBeInTheDocument()
  })

  it('em outro dia mostra o valor sem botões de lançamento', () => {
    renderLista([ler], '2020-01-01')

    expect(screen.getByRole('button', { name: /valor: 12\/20 págs/i })).toBeDisabled()
    expect(screen.queryByRole('button', { name: /adicionar 1/i })).not.toBeInTheDocument()
  })

  it('hábito TEMPO continua com Iniciar e Concluir', () => {
    renderLista([
      {
        ...ler,
        id: 'h-t',
        titulo: 'Correr',
        tipo: 'TEMPO',
        duracaoMinutos: 30,
        unidade: null,
        metaDiaria: null,
        valor: null,
        estado: null,
        superou: null,
        xpDoDia: null,
        cumprido: false,
      },
    ])

    expect(screen.getByRole('button', { name: /iniciar correr/i })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /adicionar 1/i })).not.toBeInTheDocument()
  })

  it('cancelar a edição do valor exato mantém o valor e não chama a API', async () => {
    const user = userEvent.setup()
    renderLista([ler])

    await user.click(screen.getByRole('button', { name: /valor de hoje: 12\/20 págs/i }))
    await user.type(screen.getByLabelText(/valor de hoje de ler/i), '9')
    await user.click(screen.getByRole('button', { name: /^cancelar$/i }))

    expect(screen.getByRole('button', { name: /12\/20 págs/ })).toBeInTheDocument()
    expect(habitoApi.definirValorMetrica).not.toHaveBeenCalled()
  })

  it('falha no valor exato reverte e mostra o erro do servidor', async () => {
    vi.mocked(habitoApi.definirValorMetrica).mockRejectedValue(new ApiError(400, 'Valor inválido'))
    const user = userEvent.setup()
    renderLista([ler])

    await user.click(screen.getByRole('button', { name: /valor de hoje: 12\/20 págs/i }))
    const campo = screen.getByLabelText(/valor de hoje de ler/i)
    await user.clear(campo)
    await user.type(campo, '7')
    await user.click(screen.getByRole('button', { name: /^salvar$/i }))

    expect(await screen.findByText('Valor inválido')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /12\/20 págs/ })).toBeInTheDocument()
  })

  it('adota o valor do servidor quando a lista é recarregada sem toques em voo', () => {
    const { rerender } = renderLista([ler])

    rerender(
      <ToastProvider>
        <MemoryRouter>
          <HabitoDoDiaLista
            habitos={[{ ...ler, valor: 30, xpDoDia: 10, horarioPreferencial: '07:30:00' }]}
            data={hoje}
            onAtualizado={vi.fn()}
          />
        </MemoryRouter>
      </ToastProvider>,
    )

    expect(screen.getByRole('button', { name: /30\/20 págs/ })).toBeInTheDocument()
    expect(screen.getByText('Superou +10')).toBeInTheDocument()
    expect(screen.getByText(/preferência 07:30/)).toBeInTheDocument()
  })

  it('sem XP vindo do servidor calcula o XP do valor atual', () => {
    renderLista([{ ...ler, xpDoDia: null, unidade: null }])

    expect(screen.getByText('+6 XP')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /valor de hoje: 12\/20\./i })).toBeInTheDocument()
  })
})
