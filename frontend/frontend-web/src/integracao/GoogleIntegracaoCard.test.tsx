import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../auth/api/authApi'
import { GoogleIntegracaoCard } from './GoogleIntegracaoCard'
import * as api from './integracaoGoogleApi'
import * as navegacao from './navegacaoExterna'

vi.mock('./integracaoGoogleApi')
vi.mock('./navegacaoExterna')

const DESCONECTADO = {
  disponivel: true,
  conectado: false,
  situacao: null,
  conectadoEm: null,
  permissaoAgenda: false,
  janelaOcupacao: null,
} as const
const CONECTADO = {
  disponivel: true,
  conectado: true,
  situacao: 'ATIVA',
  conectadoEm: '2026-12-01T10:00:00Z',
  permissaoAgenda: false,
  janelaOcupacao: null,
} as const
const COM_PERMISSAO = { ...CONECTADO, permissaoAgenda: true } as const
const COM_DESCONTO = { ...COM_PERMISSAO, janelaOcupacao: { inicio: '18:00', fim: '23:00' } } as const
const REVOGADO = { ...CONECTADO, situacao: 'REVOGADA' } as const

describe('GoogleIntegracaoCard', () => {
  beforeEach(() => {
    vi.mocked(api.buscarStatusGoogle).mockReset()
    vi.mocked(api.pedirUrlConsentimentoGoogle).mockReset()
    vi.mocked(api.desconectarGoogle).mockReset()
    vi.mocked(api.salvarOcupacaoGoogle).mockReset()
    vi.mocked(api.desativarOcupacaoGoogle).mockReset()
    vi.mocked(navegacao.irParaUrlExterna).mockReset()
  })

  it('conectado mostra Conectado e Desconectar', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue(CONECTADO)

    render(<GoogleIntegracaoCard />)

    expect(await screen.findByText('Conectado')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Desconectar' })).toBeEnabled()
    expect(screen.queryByRole('button', { name: 'Conectar' })).not.toBeInTheDocument()
  })

  it('sem conexão mostra Conectar e o aviso do título', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue(DESCONECTADO)

    render(<GoogleIntegracaoCard />)

    expect(await screen.findByRole('button', { name: 'Conectar' })).toBeInTheDocument()
    expect(screen.getByText(/título/)).toBeInTheDocument()
    expect(screen.getByText(/"Controle de Rotina"/)).toBeInTheDocument()
  })

  it('conectar leva o navegador à URL de consentimento', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.pedirUrlConsentimentoGoogle).mockResolvedValue('https://accounts.google.com/auth?state=abc')

    render(<GoogleIntegracaoCard />)
    fireEvent.click(await screen.findByRole('button', { name: 'Conectar' }))

    await waitFor(() => expect(navegacao.irParaUrlExterna).toHaveBeenCalledWith('https://accounts.google.com/auth?state=abc'))
  })

  it('REVOGADA mostra Reconectar e Desconectar', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue(REVOGADO)

    render(<GoogleIntegracaoCard />)

    expect(await screen.findByRole('alert')).toHaveTextContent(/revogado/i)
    expect(screen.getByRole('button', { name: 'Reconectar' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Desconectar' })).toBeEnabled()
    expect(screen.queryByText('Conectado')).not.toBeInTheDocument()
  })

  it('clique duplo em conectar faz um único pedido', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.pedirUrlConsentimentoGoogle).mockReturnValue(new Promise(() => {}))

    render(<GoogleIntegracaoCard />)
    const botao = await screen.findByRole('button', { name: 'Conectar' })
    fireEvent.click(botao)
    fireEvent.click(botao)

    await waitFor(() => expect(api.pedirUrlConsentimentoGoogle).toHaveBeenCalledTimes(1))
    expect(screen.getByRole('button', { name: /abrindo o google/i })).toBeDisabled()
  })

  it('desconectar cancelado não chama a API e continua conectado', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue(CONECTADO)

    render(<GoogleIntegracaoCard />)
    fireEvent.click(await screen.findByRole('button', { name: 'Desconectar' }))
    const dialogo = await screen.findByRole('dialog')
    expect(dialogo).toHaveTextContent(/"Controle de Rotina" será apagado no Google/)
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Cancelar' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(api.desconectarGoogle).not.toHaveBeenCalled()
    expect(screen.getByText('Conectado')).toBeInTheDocument()
  })

  it('desconectar confirmado volta a mostrar Conectar', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue(CONECTADO)
    vi.mocked(api.desconectarGoogle).mockResolvedValue()

    render(<GoogleIntegracaoCard />)
    fireEvent.click(await screen.findByRole('button', { name: 'Desconectar' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Desconectar' }))

    expect(await screen.findByRole('button', { name: 'Conectar' })).toBeInTheDocument()
    expect(api.desconectarGoogle).toHaveBeenCalledTimes(1)
  })

  it('integração indisponível não mostra botões', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue({ ...DESCONECTADO, disponivel: false })

    render(<GoogleIntegracaoCard />)

    expect(await screen.findByText(/não está disponível/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Conectar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Desconectar' })).not.toBeInTheDocument()
  })

  it('status 500/HTML mostra erro e tenta de novo', async () => {
    vi.mocked(api.buscarStatusGoogle)
      .mockRejectedValueOnce(new ApiError(500, 'Resposta inválida da API (não é JSON).'))
      .mockResolvedValueOnce(DESCONECTADO)

    render(<GoogleIntegracaoCard />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Resposta inválida da API (não é JSON).')
    expect(screen.queryByRole('button', { name: 'Conectar' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('button', { name: 'Conectar' })).toBeInTheDocument()
  })

  it('503 ao conectar mostra a mensagem e não sai da página', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue(DESCONECTADO)
    vi.mocked(api.pedirUrlConsentimentoGoogle).mockRejectedValue(
      new ApiError(503, 'A integração com o Google não está configurada neste servidor.', 'Integração com Google indisponível'),
    )

    render(<GoogleIntegracaoCard />)
    fireEvent.click(await screen.findByRole('button', { name: 'Conectar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('não está configurada neste servidor')
    expect(navegacao.irParaUrlExterna).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Conectar' })).toBeEnabled()
  })

  it('502 ao desconectar mostra Google indisponível e continua conectado', async () => {
    vi.mocked(api.buscarStatusGoogle).mockResolvedValue(CONECTADO)
    vi.mocked(api.desconectarGoogle).mockRejectedValue(new ApiError(502, 'Google indisponível', 'Google indisponível'))

    render(<GoogleIntegracaoCard />)
    fireEvent.click(await screen.findByRole('button', { name: 'Desconectar' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Desconectar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Google indisponível')
    expect(screen.getByText('Conectado')).toBeInTheDocument()
  })

  describe('descontar compromissos', () => {
    async function preencher(inicio: string, fim: string) {
      fireEvent.change(await screen.findByLabelText('Início'), { target: { value: inicio } })
      fireEvent.change(screen.getByLabelText('Fim'), { target: { value: fim } })
      fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    }

    it('sem permissão leva ao consentimento com o escopo de leitura', async () => {
      vi.mocked(api.buscarStatusGoogle).mockResolvedValue(CONECTADO)
      vi.mocked(api.pedirUrlConsentimentoGoogle).mockResolvedValue('https://accounts.google.com/auth?state=x')

      render(<GoogleIntegracaoCard />)
      fireEvent.click(await screen.findByRole('button', { name: 'Autorizar leitura da agenda' }))

      await waitFor(() =>
        expect(navegacao.irParaUrlExterna).toHaveBeenCalledWith('https://accounts.google.com/auth?state=x'),
      )
      expect(api.pedirUrlConsentimentoGoogle).toHaveBeenCalledWith(true)
      expect(screen.queryByLabelText('Início')).not.toBeInTheDocument()
    })

    it('explica o que é lido e o que é guardado', async () => {
      vi.mocked(api.buscarStatusGoogle).mockResolvedValue(CONECTADO)

      render(<GoogleIntegracaoCard />)

      expect(await screen.findByText(/próximos 30 dias da agenda principal/i)).toHaveTextContent(
        /só o total por dia dentro da janela/i,
      )
    })

    it('salvar 18:00–23:00 mostra o desconto ativo', async () => {
      vi.mocked(api.buscarStatusGoogle).mockResolvedValue(COM_PERMISSAO)
      vi.mocked(api.salvarOcupacaoGoogle).mockResolvedValue(COM_DESCONTO)

      render(<GoogleIntegracaoCard />)
      await preencher('18:00', '23:00')

      expect(await screen.findByText(/desconto ativo das 18:00 às 23:00/i)).toBeInTheDocument()
      expect(api.salvarOcupacaoGoogle).toHaveBeenCalledWith('18:00', '23:00')
    })

    it.each([
      ['20:00', '20:00'],
      ['22:00', '19:00'],
      ['', '19:00'],
      ['19:00', ''],
    ])('janela inválida %s–%s mostra o erro sem chamar a API', async (inicio, fim) => {
      vi.mocked(api.buscarStatusGoogle).mockResolvedValue(COM_PERMISSAO)

      render(<GoogleIntegracaoCard />)
      await preencher(inicio, fim)

      expect(await screen.findByText('O fim precisa ser depois do início.')).toBeInTheDocument()
      expect(api.salvarOcupacaoGoogle).not.toHaveBeenCalled()
    })

    it.each([
      [409, 'Permissão de agenda não concedida'],
      [500, 'Erro interno'],
    ])('salvar respondendo %i mostra a mensagem e mantém a janela anterior', async (codigo, mensagem) => {
      vi.mocked(api.buscarStatusGoogle).mockResolvedValue(COM_DESCONTO)
      vi.mocked(api.salvarOcupacaoGoogle).mockRejectedValue(new ApiError(codigo, mensagem))

      render(<GoogleIntegracaoCard />)
      await preencher('19:00', '22:00')

      expect(await screen.findByRole('alert')).toHaveTextContent(mensagem)
      expect(screen.getByText(/desconto ativo das 18:00 às 23:00/i)).toBeInTheDocument()
    })

    it('sem permissão mas com janela guardada ainda permite desativar', async () => {
      vi.mocked(api.buscarStatusGoogle).mockResolvedValue({ ...COM_DESCONTO, permissaoAgenda: false })
      vi.mocked(api.desativarOcupacaoGoogle).mockResolvedValue()

      render(<GoogleIntegracaoCard />)
      fireEvent.click(await screen.findByRole('button', { name: 'Desativar desconto' }))

      await waitFor(() =>
        expect(screen.queryByRole('button', { name: 'Desativar desconto' })).not.toBeInTheDocument(),
      )
      expect(api.desativarOcupacaoGoogle).toHaveBeenCalledTimes(1)
      expect(screen.queryByText(/desconto ativo/i)).not.toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Autorizar leitura da agenda' })).toBeInTheDocument()
    })

    it('desativar remove o desconto ativo', async () => {
      vi.mocked(api.buscarStatusGoogle).mockResolvedValue(COM_DESCONTO)
      vi.mocked(api.desativarOcupacaoGoogle).mockResolvedValue()

      render(<GoogleIntegracaoCard />)
      fireEvent.click(await screen.findByRole('button', { name: 'Desativar desconto' }))

      await waitFor(() => expect(screen.queryByText(/desconto ativo/i)).not.toBeInTheDocument())
      expect(api.desativarOcupacaoGoogle).toHaveBeenCalledTimes(1)
    })

    it.each([
      [409, 'Conflito'],
      [500, 'Erro interno'],
    ])('desativar respondendo %i mantém o desconto ativo', async (codigo, mensagem) => {
      vi.mocked(api.buscarStatusGoogle).mockResolvedValue(COM_DESCONTO)
      vi.mocked(api.desativarOcupacaoGoogle).mockRejectedValue(new ApiError(codigo, mensagem))

      render(<GoogleIntegracaoCard />)
      fireEvent.click(await screen.findByRole('button', { name: 'Desativar desconto' }))

      expect(await screen.findByRole('alert')).toHaveTextContent(mensagem)
      expect(screen.getByText(/desconto ativo das 18:00 às 23:00/i)).toBeInTheDocument()
    })

    it('conexão revogada ou inexistente não oferece o desconto', async () => {
      vi.mocked(api.buscarStatusGoogle).mockResolvedValue({ ...COM_DESCONTO, situacao: 'REVOGADA' })

      render(<GoogleIntegracaoCard />)

      await screen.findByRole('button', { name: 'Reconectar' })
      expect(screen.queryByText(/descontar compromissos/i)).not.toBeInTheDocument()
      expect(screen.queryByLabelText('Início')).not.toBeInTheDocument()
    })
  })
})
