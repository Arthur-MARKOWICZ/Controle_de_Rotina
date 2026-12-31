import { useState } from 'react'
import { createBrowserRouter, Navigate, Route, RouterProvider, Routes, useLocation } from 'react-router-dom'

import { ProtectedRoute } from './auth/components/ProtectedRoute'
import { LoginPage } from './auth/pages/LoginPage'
import { AuthProvider } from './auth/session/AuthContext'
import { AppShell } from './layout/AppShell'
import { DocumentTitle } from './layout/DocumentTitle'
import { RedirecionarObjetivos } from './layout/RedirecionarObjetivos'
import { LimiteDeErro } from './feedback/LimiteDeErro'
import { Skeleton } from './feedback/Skeleton'
import { paginaSobDemanda } from './lazy/paginaSobDemanda'
import { ThemeProvider } from './theme/ThemeProvider'

// Só o login e o shell vão no JavaScript inicial; cada tela é baixada quando a rota abre.
const carregando = <Skeleton variant="tarefas-lista" />

const McpAutorizarPage = paginaSobDemanda(
  async () => ({ default: (await import('./mcp/McpAutorizarPage')).McpAutorizarPage }),
  carregando,
)
const McpIntegracaoPage = paginaSobDemanda(
  async () => ({ default: (await import('./mcp/McpIntegracaoPage')).McpIntegracaoPage }),
  carregando,
)
const CadastroPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/CadastroPage')).CadastroPage }),
  carregando,
)
const ConfirmarEmailPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/ConfirmarEmailPage')).ConfirmarEmailPage }),
  carregando,
)
const EsqueciSenhaPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/EsqueciSenhaPage')).EsqueciSenhaPage }),
  carregando,
)
const PerfilPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/PerfilPage')).PerfilPage }),
  carregando,
)
const PerfilAparenciaPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/perfil/PerfilAparenciaPage')).PerfilAparenciaPage }),
  carregando,
)
const PerfilContaPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/perfil/PerfilContaPage')).PerfilContaPage }),
  carregando,
)
const PerfilDadosPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/perfil/PerfilDadosPage')).PerfilDadosPage }),
  carregando,
)
const PerfilSegurancaPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/perfil/PerfilSegurancaPage')).PerfilSegurancaPage }),
  carregando,
)
const PerfilXpPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/perfil/PerfilXpPage')).PerfilXpPage }),
  carregando,
)
const RedefinirSenhaPage = paginaSobDemanda(
  async () => ({ default: (await import('./auth/pages/RedefinirSenhaPage')).RedefinirSenhaPage }),
  carregando,
)
const CalendarioPage = paginaSobDemanda(
  async () => ({ default: (await import('./calendario/pages/CalendarioPage')).CalendarioPage }),
  carregando,
)
const CapacidadePage = paginaSobDemanda(
  async () => ({ default: (await import('./capacidade/pages/CapacidadePage')).CapacidadePage }),
  carregando,
)
const DecidirDrawer = paginaSobDemanda(
  async () => ({ default: (await import('./decidir/DecidirDrawer')).DecidirDrawer }),
  null,
)
const DecidirPage = paginaSobDemanda(
  async () => ({ default: (await import('./decidir/pages/DecidirPage')).DecidirPage }),
  carregando,
)
const HabitoDrawer = paginaSobDemanda(
  async () => ({ default: (await import('./habito/HabitoDrawer')).HabitoDrawer }),
  null,
)
const HabitoPaginaPage = paginaSobDemanda(
  async () => ({ default: (await import('./habito/pages/HabitoPaginaPage')).HabitoPaginaPage }),
  carregando,
)
const HabitosHistoricoPage = paginaSobDemanda(
  async () => ({ default: (await import('./habito/pages/HabitosHistoricoPage')).HabitosHistoricoPage }),
  carregando,
)
const HabitosPage = paginaSobDemanda(
  async () => ({ default: (await import('./habito/pages/HabitosPage')).HabitosPage }),
  carregando,
)
const HistoricoPage = paginaSobDemanda(
  async () => ({ default: (await import('./historico/pages/HistoricoPage')).HistoricoPage }),
  carregando,
)
const GithubRetornoPage = paginaSobDemanda(
  async () => ({ default: (await import('./integracao/GithubRetornoPage')).GithubRetornoPage }),
  carregando,
)
const GoogleRetornoPage = paginaSobDemanda(
  async () => ({ default: (await import('./integracao/GoogleRetornoPage')).GoogleRetornoPage }),
  carregando,
)
const SlackRetornoPage = paginaSobDemanda(
  async () => ({ default: (await import('./integracao/SlackRetornoPage')).SlackRetornoPage }),
  carregando,
)
const IntegracoesPage = paginaSobDemanda(
  async () => ({ default: (await import('./integracao/IntegracoesPage')).IntegracoesPage }),
  carregando,
)
const SugestoesPage = paginaSobDemanda(
  async () => ({ default: (await import('./integracao/pages/SugestoesPage')).SugestoesPage }),
  carregando,
)
const PrivacidadePage = paginaSobDemanda(
  async () => ({ default: (await import('./legal/PrivacidadePage')).PrivacidadePage }),
  carregando,
)
const TermosPage = paginaSobDemanda(
  async () => ({ default: (await import('./legal/TermosPage')).TermosPage }),
  carregando,
)
const AjudaPage = paginaSobDemanda(
  async () => ({ default: (await import('./ajuda/AjudaPage')).AjudaPage }),
  carregando,
)
const ObjetivoDrawer = paginaSobDemanda(
  async () => ({ default: (await import('./objetivo/ObjetivoDrawer')).ObjetivoDrawer }),
  null,
)
const ObjetivoDetalhePage = paginaSobDemanda(
  async () => ({ default: (await import('./objetivo/pages/ObjetivoDetalhePage')).ObjetivoDetalhePage }),
  carregando,
)
const PlanejarAnoPage = paginaSobDemanda(
  async () => ({ default: (await import('./objetivo/pages/PlanejarAnoPage')).PlanejarAnoPage }),
  carregando,
)
const ObjetivosPage = paginaSobDemanda(
  async () => ({ default: (await import('./objetivo/pages/ObjetivosPage')).ObjetivosPage }),
  carregando,
)
const HomePage = paginaSobDemanda(
  async () => ({ default: (await import('./pages/HomePage')).HomePage }),
  carregando,
)
const ProjetoFormPage = paginaSobDemanda(
  async () => ({ default: (await import('./projeto/pages/ProjetoFormPage')).ProjetoFormPage }),
  carregando,
)
const ProjetoDrawer = paginaSobDemanda(
  async () => ({ default: (await import('./projeto/ProjetoDrawer')).ProjetoDrawer }),
  null,
)
const ProjetosPage = paginaSobDemanda(
  async () => ({ default: (await import('./projeto/pages/ProjetosPage')).ProjetosPage }),
  carregando,
)
const RevisaoPage = paginaSobDemanda(
  async () => ({ default: (await import('./revisao/RevisaoPage')).RevisaoPage }),
  carregando,
)
const TagsPage = paginaSobDemanda(
  async () => ({ default: (await import('./tag/pages/TagsPage')).TagsPage }),
  carregando,
)
const TarefasPage = paginaSobDemanda(
  async () => ({ default: (await import('./tarefa/pages/TarefasPage')).TarefasPage }),
  carregando,
)
// Ficha que substitui a lista, não um drawer: tem Skeleton e recebe o foco.
const TarefaDrawer = paginaSobDemanda(
  async () => ({ default: (await import('./tarefa/TarefaDrawer')).TarefaDrawer }),
  carregando,
)

function Rotas() {
  return (
    <>
      <DocumentTitle />
      <Routes>
        <Route path="/cadastro" element={<CadastroPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/esqueci-senha" element={<EsqueciSenhaPage />} />
        <Route path="/redefinir-senha" element={<RedefinirSenhaPage />} />
        <Route path="/confirmar-email" element={<ConfirmarEmailPage />} />
        <Route path="/privacidade" element={<PrivacidadePage />} />
        <Route path="/termos" element={<TermosPage />} />
        <Route path="/ajuda" element={<AjudaPage />} />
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
          <Route path="/perfil/integracoes/notion" element={<IntegracoesPage servico="notion" />} />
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
          <Route path="/metas" element={<ObjetivosPage />}>
            <Route path="nova" element={<ObjetivoDrawer />} />
          </Route>
          <Route path="/metas/planejar" element={<PlanejarAnoPage />} />
          <Route path="/metas/:id" element={<ObjetivoDetalhePage />}>
            <Route path="editar" element={<ObjetivoDrawer />} />
          </Route>
          <Route path="/objetivos/*" element={<RedirecionarObjetivos />} />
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

// Dentro do router: fora dele o React Router captura antes e mostra a própria página de erro.
function RotasComLimite() {
  const { pathname } = useLocation()
  return (
    <LimiteDeErro caminho={pathname}>
      <Rotas />
    </LimiteDeErro>
  )
}

export default function App() {
  // Data router (e não BrowserRouter) porque `useBlocker` só existe nele; as rotas continuam em <Routes>.
  // Criado por montagem: lê a URL atual no momento em que o App sobe (os testes trocam a URL antes).
  const [router] = useState(() => createBrowserRouter([{ path: '*', element: <RotasComLimite /> }]))
  return (
    <LimiteDeErro>
      <ThemeProvider>
        <AuthProvider>
          <RouterProvider router={router} />
        </AuthProvider>
      </ThemeProvider>
    </LimiteDeErro>
  )
}
