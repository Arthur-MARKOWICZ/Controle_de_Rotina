import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import * as api from './integracaoNotionApi'
import { NotionIntegracaoCard } from './NotionIntegracaoCard'

vi.mock('./integracaoNotionApi')

const DESCONECTADO: api.StatusIntegracaoNotion = { disponivel: true, conectado: false, conectadoEm: null }
const CONECTADO: api.StatusIntegracaoNotion = {
  disponivel: true,
  conectado: true,
  conectadoEm: '2026-12-23T15:00:00Z',
}
const BASES = [
  { id: 'base-1', nome: 'Faculdade' },
  { id: 'base-2', nome: 'Leituras' },
]
const COLUNAS: api.ColunasNotion = {
  titulo: { id: 'title', nome: 'Nome' },
  prazo: [
    { id: 'praz', nome: 'Entrega' },
    { id: 'criada', nome: 'Criada em' },
  ],
  estimativa: [{ id: 'esti', nome: 'Estimativa' }],
  conclusao: [{ id: 'situ', nome: 'Situação' }],
}
const PADRAO: api.PedidoImportacaoNotion = {
  baseId: 'base-1',
  prazo: 'praz',
  estimativa: 'esti',
  unidade: 'MINUTOS',
  conclusao: 'situ',
}

function previa(titulos: string[], extra: Partial<api.PreviaNotion> = {}): api.PreviaNotion {
  return {
    novas: titulos.map((titulo) => ({ titulo, prazo: null, duracaoMinutos: 30, avisos: [] })),
    ignoradas: [],
    restantes: 0,
    leituraParcial: false,
    ...extra,
  }
}

const montar = () =>
  render(
    <MemoryRouter>
      <NotionIntegracaoCard />
    </MemoryRouter>,
  )

const botaoImportar = () => screen.getByRole('button', { name: /^Import/ })
const escolher = (rotulo: string | RegExp, valor: string) =>
  fireEvent.change(screen.getByRole('combobox', { name: rotulo }), { target: { value: valor } })

async function conectado() {
  vi.mocked(api.buscarStatusNotion).mockResolvedValue(CONECTADO)
  montar()
  await screen.findByRole('button', { name: /^Importar \d/ })
}

describe('NotionIntegracaoCard', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(api.listarBasesNotion).mockResolvedValue(BASES)
    vi.mocked(api.buscarColunasNotion).mockResolvedValue(COLUNAS)
    vi.mocked(api.preverImportacaoNotion).mockResolvedValue(previa(['Relatório', 'Slides']))
  })

  it('desconectado pede o token mascarado e explica como obtê-lo', async () => {
    vi.mocked(api.buscarStatusNotion).mockResolvedValue(DESCONECTADO)
    montar()

    expect(await screen.findByLabelText(/token de integração do notion/i)).toHaveAttribute('type', 'password')
    expect(screen.getByText(/integração interna.*compartilhe/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Conectar' })).toBeInTheDocument()
    expect(api.listarBasesNotion).not.toHaveBeenCalled()
  })

  it('token vazio não dispara a conexão', async () => {
    vi.mocked(api.buscarStatusNotion).mockResolvedValue(DESCONECTADO)
    montar()
    await screen.findByLabelText(/token de integração/i)

    fireEvent.click(screen.getByRole('button', { name: 'Conectar' }))

    expect(api.conectarNotion).not.toHaveBeenCalled()
  })

  it('conecta uma única vez e passa a mostrar a prévia', async () => {
    vi.mocked(api.buscarStatusNotion).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.conectarNotion).mockResolvedValue(CONECTADO)
    montar()
    fireEvent.change(await screen.findByLabelText(/token de integração/i), { target: { value: ' ntn_abc ' } })

    const botao = screen.getByRole('button', { name: 'Conectar' })
    fireEvent.click(botao)
    fireEvent.click(botao)

    expect(await screen.findByRole('button', { name: 'Importar 2 tarefas' })).toBeEnabled()
    expect(api.conectarNotion).toHaveBeenCalledTimes(1)
    expect(api.conectarNotion).toHaveBeenCalledWith('ntn_abc')
    expect(screen.queryByLabelText(/token de integração/i)).not.toBeInTheDocument()
  })

  it('token recusado mostra o erro e continua desconectado', async () => {
    vi.mocked(api.buscarStatusNotion).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.conectarNotion).mockRejectedValue(new ApiError(422, 'Token do Notion inválido'))
    montar()
    fireEvent.change(await screen.findByLabelText(/token de integração/i), { target: { value: 'ntn_x' } })

    fireEvent.click(screen.getByRole('button', { name: 'Conectar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Token do Notion inválido')
    expect(screen.getByLabelText(/token de integração/i)).toBeInTheDocument()
    expect(api.listarBasesNotion).not.toHaveBeenCalled()
  })

  it('indisponível informa e não pede token', async () => {
    vi.mocked(api.buscarStatusNotion).mockResolvedValue({ ...DESCONECTADO, disponivel: false })
    montar()

    expect(await screen.findByText(/não está disponível/i)).toBeInTheDocument()
    expect(screen.queryByLabelText(/token de integração/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Conectar' })).not.toBeInTheDocument()
  })

  it('erro ao carregar o status mostra o erro e tenta de novo', async () => {
    vi.mocked(api.buscarStatusNotion)
      .mockRejectedValueOnce(new ApiError(500, 'Resposta inválida da API (não é JSON).'))
      .mockResolvedValueOnce(DESCONECTADO)
    montar()

    expect(await screen.findByRole('alert')).toHaveTextContent('Resposta inválida da API (não é JSON).')
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('button', { name: 'Conectar' })).toBeInTheDocument()
  })

  it('pré-seleciona a primeira base, as primeiras colunas compatíveis e minutos', async () => {
    await conectado()

    expect(screen.getByRole('combobox', { name: 'Base' })).toHaveValue('base-1')
    expect(screen.getByRole('combobox', { name: 'Prazo' })).toHaveValue('praz')
    expect(screen.getByRole('combobox', { name: 'Estimativa' })).toHaveValue('esti')
    expect(screen.getByRole('combobox', { name: /conclu/i })).toHaveValue('situ')
    expect(screen.getByRole('combobox', { name: /unidade/i })).toHaveValue('MINUTOS')
    expect(api.preverImportacaoNotion).toHaveBeenLastCalledWith(PADRAO)
  })

  it('base sem colunas compatíveis prevê só com o título', async () => {
    vi.mocked(api.buscarColunasNotion).mockResolvedValue({ ...COLUNAS, prazo: [], estimativa: [], conclusao: [] })

    await conectado()

    expect(api.preverImportacaoNotion).toHaveBeenLastCalledWith({
      ...PADRAO,
      prazo: null,
      estimativa: null,
      conclusao: null,
    })
  })

  it('mostra linhas, avisos, motivos e contagens', async () => {
    vi.mocked(api.preverImportacaoNotion).mockResolvedValue({
      novas: [
        { titulo: 'Relatório', prazo: '2027-01-13T02:59:00Z', duracaoMinutos: 90, avisos: [] },
        { titulo: 'Capítulo 4', prazo: null, duracaoMinutos: 30, avisos: ['SEM_ESTIMATIVA', 'PRAZO_PASSADO'] },
      ],
      ignoradas: [
        { titulo: '', motivo: 'SEM_TITULO' },
        { titulo: 'Artigo', motivo: 'JA_IMPORTADA' },
        { titulo: 'Entregue', motivo: 'CONCLUIDA' },
      ],
      restantes: 0,
      leituraParcial: false,
    })

    await conectado()

    const tabela = screen.getByRole('table')
    expect(within(tabela).getByRole('row', { name: /Relatório/ })).toHaveTextContent('12/01/2027')
    const comAviso = within(tabela).getByRole('row', { name: /Capítulo 4/ })
    expect(comAviso).toHaveTextContent(/sem estimativa/i)
    expect(comAviso).toHaveTextContent(/prazo.*passou/i)
    expect(within(tabela).getByRole('row', { name: /Artigo/ })).toHaveTextContent(/já importada/i)
    expect(within(tabela).getByRole('row', { name: /Entregue/ })).toHaveTextContent(/concluída/i)
    expect(tabela).toHaveTextContent(/sem título/i)
    expect(screen.getByText(/2 novas/)).toBeInTheDocument()
    expect(botaoImportar()).toHaveTextContent('Importar 2 tarefas')
  })

  it('avisa sobre o restante e a leitura parcial', async () => {
    vi.mocked(api.preverImportacaoNotion).mockResolvedValue(previa(['A'], { restantes: 120, leituraParcial: true }))

    await conectado()

    expect(screen.getByText(/restam 120/i)).toBeInTheDocument()
    expect(screen.getByText(/parcial/i)).toBeInTheDocument()
  })

  it('sem tarefas novas o botão fica desabilitado', async () => {
    vi.mocked(api.preverImportacaoNotion).mockResolvedValue(previa([]))

    await conectado()

    expect(botaoImportar()).toBeDisabled()
  })

  it('sem bases explica como compartilhar e não pede prévia', async () => {
    vi.mocked(api.buscarStatusNotion).mockResolvedValue(CONECTADO)
    vi.mocked(api.listarBasesNotion).mockResolvedValue([])
    montar()

    expect(await screen.findByText(/compartilh/i)).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(api.preverImportacaoNotion).not.toHaveBeenCalled()
  })

  it('mudar coluna ou unidade refaz a prévia', async () => {
    await conectado()

    escolher('Prazo', '')
    await waitFor(() => expect(api.preverImportacaoNotion).toHaveBeenLastCalledWith({ ...PADRAO, prazo: null }))
    escolher(/unidade/i, 'HORAS')

    await waitFor(() =>
      expect(api.preverImportacaoNotion).toHaveBeenLastCalledWith({ ...PADRAO, prazo: null, unidade: 'HORAS' }),
    )
  })

  it('resposta atrasada de uma escolha antiga não substitui a atual', async () => {
    await conectado()
    let responderAntiga!: (p: api.PreviaNotion) => void
    vi.mocked(api.preverImportacaoNotion)
      .mockReturnValueOnce(new Promise((ok) => (responderAntiga = ok)))
      .mockResolvedValueOnce(previa(['Atual']))

    escolher('Prazo', 'criada')
    await waitFor(() => expect(api.preverImportacaoNotion).toHaveBeenCalledTimes(2))
    expect(screen.queryByText('Relatório')).not.toBeInTheDocument()
    escolher('Prazo', '')
    expect(await screen.findByText('Atual')).toBeInTheDocument()
    await act(async () => responderAntiga(previa(['Antiga'])))

    expect(screen.queryByText('Antiga')).not.toBeInTheDocument()
    expect(screen.getByText('Atual')).toBeInTheDocument()
  })

  it('tentar de novo mantém a base e as colunas escolhidas', async () => {
    await conectado()
    escolher('Base', 'base-2')
    await waitFor(() => expect(botaoImportar()).toBeEnabled())
    escolher('Prazo', 'criada')
    await waitFor(() => expect(botaoImportar()).toBeEnabled())
    escolher(/conclu/i, '')
    await waitFor(() => expect(botaoImportar()).toBeEnabled())
    vi.mocked(api.preverImportacaoNotion).mockRejectedValueOnce(new ApiError(502, 'Notion indisponível'))
    escolher(/unidade/i, 'HORAS')

    fireEvent.click(await screen.findByRole('button', { name: 'Tentar de novo' }))

    await waitFor(() => expect(botaoImportar()).toBeEnabled())
    expect(api.preverImportacaoNotion).toHaveBeenLastCalledWith({
      ...PADRAO,
      baseId: 'base-2',
      prazo: 'criada',
      conclusao: null,
      unidade: 'HORAS',
    })
    expect(screen.getByRole('combobox', { name: 'Base' })).toHaveValue('base-2')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('tentar de novo troca só a coluna que deixou de existir', async () => {
    vi.mocked(api.importarNotion).mockRejectedValue(new ApiError(422, 'Coluna inválida'))
    await conectado()
    escolher('Prazo', 'criada')
    await waitFor(() => expect(botaoImportar()).toBeEnabled())
    fireEvent.click(botaoImportar())
    await screen.findByRole('alert')
    vi.mocked(api.buscarColunasNotion).mockResolvedValue({ ...COLUNAS, prazo: [{ id: 'praz', nome: 'Entrega' }] })

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    await waitFor(() => expect(api.preverImportacaoNotion).toHaveBeenLastCalledWith(PADRAO))
  })

  it.each([true, false])(
    'tentar de novo com a base escolhida sumida não mistura a antiga (colunas da nova falham: %s)',
    async (falhaNaNova) => {
      vi.mocked(api.importarNotion).mockRejectedValue(new ApiError(422, 'Base não encontrada no Notion'))
      await conectado()
      escolher('Base', 'base-2')
      await waitFor(() => expect(botaoImportar()).toBeEnabled())
      fireEvent.click(botaoImportar())
      await screen.findByRole('alert')
      vi.mocked(api.listarBasesNotion).mockResolvedValue([BASES[0]])
      vi.mocked(api.buscarColunasNotion).mockReset().mockImplementation(async (id) => {
        if (id === 'base-2' || falhaNaNova) throw new ApiError(422, `Falhou em ${id}`)
        return COLUNAS
      })

      fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

      if (falhaNaNova) {
        expect(await screen.findByRole('alert')).toHaveTextContent('Falhou em base-1')
        expect(screen.queryByRole('combobox', { name: 'Prazo' })).not.toBeInTheDocument()
      } else {
        await waitFor(() => expect(api.preverImportacaoNotion).toHaveBeenLastCalledWith(PADRAO))
        await waitFor(() => expect(botaoImportar()).toBeEnabled())
        expect(screen.queryByRole('alert')).not.toBeInTheDocument()
      }
      expect(api.buscarColunasNotion).not.toHaveBeenCalledWith('base-2')
    },
  )

  it('prévia recusada por outra em andamento é repetida sem mostrar erro', async () => {
    const ocupado = 'Importação do Notion em andamento'
    vi.mocked(api.buscarStatusNotion).mockResolvedValue(CONECTADO)
    vi.mocked(api.preverImportacaoNotion).mockRejectedValueOnce(new ApiError(409, ocupado, ocupado))
    montar()

    expect(await screen.findByRole('button', { name: 'Importar 2 tarefas' }, { timeout: 3000 })).toBeEnabled()
    expect(api.preverImportacaoNotion).toHaveBeenCalledTimes(2)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('importação recusada por outra em andamento mostra a mensagem', async () => {
    const ocupado = 'Importação do Notion em andamento'
    vi.mocked(api.importarNotion).mockRejectedValue(new ApiError(409, ocupado, ocupado))
    await conectado()

    fireEvent.click(botaoImportar())

    expect(await screen.findByRole('alert')).toHaveTextContent(ocupado)
    expect(api.importarNotion).toHaveBeenCalledTimes(1)
  })

  it('trocar de base busca as colunas dela e refaz a prévia', async () => {
    await conectado()

    escolher('Base', 'base-2')

    await waitFor(() =>
      expect(api.preverImportacaoNotion).toHaveBeenLastCalledWith({ ...PADRAO, baseId: 'base-2' }),
    )
    expect(api.buscarColunasNotion).toHaveBeenLastCalledWith('base-2')
  })

  it('importa uma vez e mostra o resultado com link para Tarefas', async () => {
    let terminar!: (r: api.ResultadoImportacaoNotion) => void
    vi.mocked(api.importarNotion).mockReturnValue(new Promise((ok) => (terminar = ok)))
    await conectado()

    const botao = botaoImportar()
    fireEvent.click(botao)
    fireEvent.click(botao)
    expect(botao).toBeDisabled()
    await act(async () => terminar({ criadas: 2, ignoradas: 3, restantes: 0, leituraParcial: false }))

    expect(api.importarNotion).toHaveBeenCalledTimes(1)
    expect(api.importarNotion).toHaveBeenCalledWith(PADRAO)
    expect(screen.getByText(/2 tarefas criadas/i)).toHaveTextContent(/3 ignoradas/i)
    expect(screen.getByRole('link', { name: /tarefas/i })).toHaveAttribute('href', '/tarefas')
  })

  it.each([
    [409, 'Importação concorrente do Notion'],
    [429, 'Notion ocupado'],
    [502, 'Notion indisponível'],
  ])('falha %i ao importar mostra o erro e mantém as escolhas', async (status, mensagem) => {
    vi.mocked(api.importarNotion).mockRejectedValue(new ApiError(status, mensagem, mensagem))
    await conectado()
    escolher(/unidade/i, 'HORAS')
    await waitFor(() => expect(botaoImportar()).toBeEnabled())

    fireEvent.click(botaoImportar())

    expect(await screen.findByRole('alert')).toHaveTextContent(mensagem)
    expect(screen.getByRole('combobox', { name: /unidade/i })).toHaveValue('HORAS')
    expect(botaoImportar()).toBeEnabled()
    expect(screen.queryByText(/criadas/i)).not.toBeInTheDocument()
  })

  it('falha na prévia mostra o erro sem permitir importar', async () => {
    vi.mocked(api.buscarStatusNotion).mockResolvedValue(CONECTADO)
    vi.mocked(api.preverImportacaoNotion).mockRejectedValue(new ApiError(422, 'Base não encontrada no Notion'))
    montar()

    expect(await screen.findByRole('alert')).toHaveTextContent('Base não encontrada no Notion')
    expect(screen.queryByRole('button', { name: /^Importar \d/ })?.hasAttribute('disabled') ?? true).toBe(true)
  })

  it.each(['listarBasesNotion', 'buscarColunasNotion', 'preverImportacaoNotion', 'importarNotion'] as const)(
    'acesso revogado em %s pede um token novo',
    async (funcao) => {
      vi.mocked(api.buscarStatusNotion).mockResolvedValue(CONECTADO)
      vi.mocked(api[funcao]).mockRejectedValue(
        new ApiError(409, 'Acesso ao Notion revogado', 'Acesso ao Notion revogado'),
      )
      montar()
      if (funcao === 'importarNotion') {
        fireEvent.click(await screen.findByRole('button', { name: 'Importar 2 tarefas' }))
      }

      expect(await screen.findByLabelText(/token de integração/i)).toBeInTheDocument()
      expect(screen.getByRole('alert')).toHaveTextContent(/revogado/i)
    },
  )

  it('desconectar confirmado volta a pedir o token', async () => {
    vi.mocked(api.desconectarNotion).mockResolvedValue()
    await conectado()

    fireEvent.click(screen.getByRole('button', { name: 'Desconectar' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Desconectar' }))

    expect(await screen.findByLabelText(/token de integração/i)).toHaveValue('')
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  it('cancelar a confirmação mantém a conexão', async () => {
    await conectado()

    fireEvent.click(screen.getByRole('button', { name: 'Desconectar' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Cancelar' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(api.desconectarNotion).not.toHaveBeenCalled()
    expect(screen.getByRole('table')).toBeInTheDocument()
  })

  it('falha ao desconectar mostra o erro e continua conectado', async () => {
    vi.mocked(api.desconectarNotion).mockRejectedValue(new ApiError(500, 'Erro interno'))
    await conectado()

    fireEvent.click(screen.getByRole('button', { name: 'Desconectar' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Desconectar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Erro interno')
    expect(screen.getByRole('table')).toBeInTheDocument()
  })

  it('a tabela rola dentro do card em tela estreita', async () => {
    await conectado()

    expect(screen.getByRole('table').closest('.integracao-notion__rolagem')).not.toBeNull()
    const css = readFileSync(resolve(__dirname, '../styles/integracoes.css'), 'utf8')
    expect(css).toMatch(/\.integracao-notion__rolagem\s*\{[^}]*overflow-x:\s*auto/)
  })
})
