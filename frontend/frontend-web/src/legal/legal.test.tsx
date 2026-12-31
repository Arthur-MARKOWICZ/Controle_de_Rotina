import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it } from 'vitest'

import App from '../App'
import { clearAccessToken } from '../auth/session/tokenStore'
import { tituloPorRota } from '../layout/documentTitle'
import { PrivacidadePage } from './PrivacidadePage'
import { TermosPage } from './TermosPage'

function renderEm(caminho: string) {
  return render(
    <MemoryRouter initialEntries={[caminho]}>
      <Routes>
        <Route path="/privacidade" element={<PrivacidadePage />} />
        <Route path="/termos" element={<TermosPage />} />
        <Route path="/ajuda" element={<p>Central de ajuda</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('páginas legais públicas', () => {
  it('deveExibirPoliticaDePrivacidadeComEscopoDoGoogle', () => {
    renderEm('/privacidade')
    expect(screen.getByRole('heading', { level: 1, name: 'Política de privacidade' })).toBeInTheDocument()
    expect(screen.getByText('calendar.app.created')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Política de Dados do Usuário/ })).toHaveAttribute(
      'href',
      'https://developers.google.com/terms/api-services-user-data-policy',
    )
  })

  it('deveExplicarALeituraOpcionalDaAgendaOQueFicaGuardadoEComoApagar', () => {
    renderEm('/privacidade')
    expect(screen.getByText('calendar.events.owned.readonly')).toBeInTheDocument()
    expect(screen.getByText(/próximos 30 dias/)).toHaveTextContent(/horários e a situação.*dias que já passaram/)
    expect(screen.getByText('Desconto de compromissos').closest('li')).toHaveTextContent(/janela.*minutos ocupados/)
    expect(screen.getByText('Desativar o desconto').closest('li')).toHaveTextContent(
      /apaga a janela e os minutos.*desconecte/,
    )
    expect(screen.getByText('24 de dezembro de 2026', { exact: false })).toBeInTheDocument()
  })

  it('deveCitarSentryENvioDeRelatoriosDeFalhaDoAppAndroid', () => {
    renderEm('/privacidade')
    expect(screen.getByRole('heading', { level: 2, name: 'Relatórios de falha do app Android' })).toBeInTheDocument()
    expect(screen.getByText(/Sentry/)).toBeInTheDocument()
    expect(screen.getByText(/api\.github\.com/)).toBeInTheDocument()
    expect(screen.queryByText(/sem dados pessoais/)).not.toBeInTheDocument()
  })

  it('deveDizerOQueVaiParaOSlack', () => {
    renderEm('/privacidade')
    expect(screen.getByRole('heading', { level: 2, name: 'Slack' })).toBeInTheDocument()
    expect(screen.getByText(/títulos.*(enviados|enviadas).*Slack/i)).toBeInTheDocument()
  })

  it('deveDizerOQueELidoDoNotionEComoOTokenEGuardado', () => {
    renderEm('/privacidade')
    const titulo = screen.getByRole('heading', { level: 2, name: 'Notion' })
    const texto = titulo.nextElementSibling
    expect(texto).toHaveTextContent(/token.*cifrado/i)
    expect(texto).toHaveTextContent(/título.*prazo.*estimativa.*conclusão/i)
    expect(screen.getByText(/desconectar o notion apaga o token/i)).toBeInTheDocument()
  })

  it('deveCitarOsMarcosEntreOsDadosGuardados', () => {
    renderEm('/privacidade')
    expect(screen.getByText('Conteúdo que você cria:').closest('li')).toHaveTextContent(/marcos/i)
  })

  it('deveCitarOResumoDiarioPorEmailOpcional', () => {
    renderEm('/privacidade')
    const trecho = screen.getAllByText(/resumo (diário )?por e-mail/i)[0]
    expect(trecho.closest('li, p, h2')).toBeInTheDocument()
    expect(document.body).toHaveTextContent(/resumo (diário )?por e-mail.*(opcional|desligad|se você (ligar|ativar))|(opcional|se você (ligar|ativar)).*resumo (diário )?por e-mail/i)
  })

  it('deveExibirTermosDeUso', () => {
    renderEm('/termos')
    expect(screen.getByRole('heading', { level: 1, name: 'Termos de uso' })).toBeInTheDocument()
    expect(screen.getByText(/Lei aplicável/)).toBeInTheDocument()
  })

  it('deveNavegarEntreTermosEPrivacidadePeloRodape', async () => {
    const user = userEvent.setup()
    renderEm('/termos')
    await user.click(screen.getAllByRole('link', { name: 'Privacidade' })[0])
    expect(screen.getByRole('heading', { level: 1, name: 'Política de privacidade' })).toBeInTheDocument()
  })

  it('rodape legal inclui Ajuda', () => {
    renderEm('/termos')
    expect(screen.getByRole('link', { name: 'Ajuda' })).toHaveAttribute('href', '/ajuda')
  })

  it('deveLinkarTermosParaPrivacidadeSemRecarregarAPagina', () => {
    renderEm('/termos')
    expect(screen.getByRole('link', { name: 'política de privacidade' })).toHaveAttribute('href', '/privacidade')
  })

  it('deveTerTituloDeAbaNasDuasRotas', () => {
    expect(tituloPorRota('/privacidade')).toBe('Privacidade · Controle de Rotina')
    expect(tituloPorRota('/termos')).toBe('Termos de uso · Controle de Rotina')
  })

  it('naoDeveRotearSubcaminhoDesconhecidoParaAPaginaLegal', () => {
    expect(tituloPorRota('/privacidade/x')).toBe('Controle de Rotina')
  })

  it.each(['/privacidade', '/termos'])('deveAbrir%sSemLoginNoApp', async (caminho) => {
    clearAccessToken()
    window.history.pushState({}, '', caminho)
    render(<App />)
    expect(screen.getByRole('status')).toHaveTextContent('Carregando…')
    expect(await screen.findByRole('heading', { level: 1 })).toBeInTheDocument()
    expect(window.location.pathname).toBe(caminho)
    expect(screen.queryByRole('button', { name: /entrar/i })).not.toBeInTheDocument()
  })

  it('deveChamarDeMetasOConteudoCriadoPeloUsuario', () => {
    renderEm('/privacidade')
    const item = screen.getByText('Conteúdo que você cria:').closest('li')
    expect(item).toHaveTextContent(/projetos, metas, hábitos/)
    expect(item).not.toHaveTextContent(/objetivo/i)
  })
})
