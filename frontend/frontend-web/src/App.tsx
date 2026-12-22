import { useState } from 'react'
import { createBrowserRouter, Navigate, Route, RouterProvider, Routes } from 'react-router-dom'

import { McpAutorizarPage } from './mcp/McpAutorizarPage'
import { McpIntegracaoPage } from './mcp/McpIntegracaoPage'
import { ProtectedRoute } from './auth/components/ProtectedRoute'
import { CadastroPage } from './auth/pages/CadastroPage'
import { EsqueciSenhaPage } from './auth/pages/EsqueciSenhaPage'
import { LoginPage } from './auth/pages/LoginPage'
import { PerfilPage } from './auth/pages/PerfilPage'
import { PerfilAparenciaPage } from './auth/pages/perfil/PerfilAparenciaPage'
import { PerfilContaPage } from './auth/pages/perfil/PerfilContaPage'
import { PerfilDadosPage } from './auth/pages/perfil/PerfilDadosPage'
import { PerfilSegurancaPage } from './auth/pages/perfil/PerfilSegurancaPage'
import { PerfilXpPage } from './auth/pages/perfil/PerfilXpPage'
import { RedefinirSenhaPage } from './auth/pages/RedefinirSenhaPage'
import { AuthProvider } from './auth/session/AuthContext'
import { CalendarioPage } from './calendario/pages/CalendarioPage'
import { CapacidadePage } from './capacidade/pages/CapacidadePage'
import { DecidirDrawer } from './decidir/DecidirDrawer'
import { DecidirPage } from './decidir/pages/DecidirPage'
import { HabitoDrawer } from './habito/HabitoDrawer'
import { HabitoPaginaPage } from './habito/pages/HabitoPaginaPage'
import { HabitosHistoricoPage } from './habito/pages/HabitosHistoricoPage'
import { HabitosPage } from './habito/pages/HabitosPage'
import { HistoricoPage } from './historico/pages/HistoricoPage'
import { GithubRetornoPage } from './integracao/GithubRetornoPage'
import { GoogleRetornoPage } from './integracao/GoogleRetornoPage'
import { SlackRetornoPage } from './integracao/SlackRetornoPage'
import { IntegracoesPage } from './integracao/IntegracoesPage'
import { SugestoesPage } from './integracao/pages/SugestoesPage'
import { AppShell } from './layout/AppShell'
import { DocumentTitle } from './layout/DocumentTitle'
import { PrivacidadePage } from './legal/PrivacidadePage'
import { TermosPage } from './legal/TermosPage'
import { ObjetivoDrawer } from './objetivo/ObjetivoDrawer'
import { ObjetivoDetalhePage } from './objetivo/pages/ObjetivoDetalhePage'
import { ObjetivosPage } from './objetivo/pages/ObjetivosPage'
import { HomePage } from './pages/HomePage'
import { ProjetoFormPage } from './projeto/pages/ProjetoFormPage'
import { ProjetoDrawer } from './projeto/ProjetoDrawer'
import { ProjetosPage } from './projeto/pages/ProjetosPage'
import { RevisaoPage } from './revisao/RevisaoPage'
import { TagsPage } from './tag/pages/TagsPage'
import { TarefasPage } from './tarefa/pages/TarefasPage'
import { TarefaDrawer } from './tarefa/TarefaDrawer'
import { ThemeProvider } from './theme/ThemeProvider'

function Rotas() {
  return (
    <>
      <DocumentTitle />
      <Routes>
        <Route path="/cadastro" element={<CadastroPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/esqueci-senha" element={<EsqueciSenhaPage />} />
        <Route path="/redefinir-senha" element={<RedefinirSenhaPage />} />
        <Route path="/privacidade" element={<PrivacidadePage />} />
        <Route path="/termos" element={<TermosPage />} />
        <Route
          element={
            <ProtectedRoute>
              <AppShell />
            </ProtectedRoute>
          }
        >
          <Route path="/" element={<Navigate to="/tarefas" replace />} />
          <Route path="/plano" element={<HomePage />} />
          <Route path="/perfil" element={<PerfilPage />} />
          <Route path="/perfil/conta" element={<PerfilContaPage />} />
          <Route path="/perfil/seguranca" element={<PerfilSegurancaPage />} />
          <Route path="/perfil/aparencia" element={<PerfilAparenciaPage />} />
          <Route path="/perfil/xp" element={<PerfilXpPage />} />
          <Route path="/perfil/dados" element={<PerfilDadosPage />} />
          <Route path="/perfil/integracoes" element={<IntegracoesPage />} />
          <Route path="/perfil/integracoes/github" element={<IntegracoesPage servico="github" />} />
          <Route path="/perfil/integracoes/google" element={<IntegracoesPage servico="google" />} />
          <Route path="/perfil/integracoes/slack" element={<IntegracoesPage servico="slack" />} />
          <Route path="/perfil/integracoes/github/retorno" element={<GithubRetornoPage />} />
          <Route path="/perfil/integracoes/google/retorno" element={<GoogleRetornoPage />} />
          <Route path="/perfil/integracoes/slack/retorno" element={<SlackRetornoPage />} />
          <Route path="/perfil/integracoes/mcp" element={<McpIntegracaoPage />} />
          <Route path="/mcp/autorizar" element={<McpAutorizarPage />} />
          <Route path="/sugestoes" element={<SugestoesPage />} />
          <Route path="/tarefas" element={<TarefasPage />}>
            <Route path="nova" element={<TarefaDrawer />} />
            <Route path=":id" element={<TarefaDrawer />} />
          </Route>
          <Route path="/decidir" element={<DecidirPage />}>
            <Route path="nova" element={<DecidirDrawer />} />
            <Route path=":id" element={<DecidirDrawer />} />
          </Route>
          <Route path="/projetos" element={<ProjetosPage />}>
            <Route path="nova" element={<ProjetoDrawer />} />
          </Route>
          <Route path="/projetos/:id" element={<ProjetoFormPage />} />
          <Route path="/objetivos" element={<ObjetivosPage />}>
            <Route path="nova" element={<ObjetivoDrawer />} />
          </Route>
          <Route path="/objetivos/:id" element={<ObjetivoDetalhePage />}>
            <Route path="editar" element={<ObjetivoDrawer />} />
          </Route>
          <Route path="/habitos" element={<HabitosPage />}>
            <Route path="nova" element={<HabitoDrawer />} />
          </Route>
          <Route path="/habitos/historico" element={<HabitosHistoricoPage />} />
          <Route path="/habitos/:id" element={<HabitoPaginaPage />} />
          <Route path="/calendario" element={<CalendarioPage />} />
          <Route path="/capacidade" element={<CapacidadePage />} />
          <Route path="/historico" element={<HistoricoPage />} />
          <Route path="/revisao" element={<RevisaoPage />} />
          <Route path="/tags" element={<TagsPage />} />
        </Route>
        <Route path="*" element={<Navigate to="/tarefas" replace />} />
      </Routes>
    </>
  )
}

export default function App() {
  // Data router (e não BrowserRouter) porque `useBlocker` só existe nele; as rotas continuam em <Routes>.
  // Criado por montagem: lê a URL atual no momento em que o App sobe (os testes trocam a URL antes).
  const [router] = useState(() => createBrowserRouter([{ path: '*', element: <Rotas /> }]))
  return (
    <ThemeProvider>
      <AuthProvider>
        <RouterProvider router={router} />
      </AuthProvider>
    </ThemeProvider>
  )
}
