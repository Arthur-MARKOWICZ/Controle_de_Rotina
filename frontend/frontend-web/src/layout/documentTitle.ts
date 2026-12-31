const SUFIXO = 'Controle de Rotina'

const ROTULOS: [RegExp, string][] = [
  [/^\/plano$/, 'Plano'],
  [/^\/tarefas$/, 'Tarefas'],
  [/^\/tarefas\/nova$/, 'Nova tarefa'],
  [/^\/tarefas\/[^/]+$/, 'Editar tarefa'],
  [/^\/decidir$/, 'Decidir'],
  [/^\/decidir\/nova$/, 'Novo item'],
  [/^\/decidir\/[^/]+$/, 'Editar item'],
  [/^\/projetos$/, 'Projetos'],
  [/^\/projetos\/nova$/, 'Novo projeto'],
  [/^\/projetos\/[^/]+$/, 'Projeto'],
  [/^\/metas$/, 'Metas'],
  [/^\/metas\/nova$/, 'Nova meta'],
  [/^\/metas\/planejar$/, 'Planejar o ano'],
  [/^\/metas\/[^/]+$/, 'Meta'],
  [/^\/metas\/[^/]+\/editar$/, 'Editar meta'],
  [/^\/habitos$/, 'Hábitos'],
  [/^\/habitos\/nova$/, 'Novo hábito'],
  [/^\/habitos\/historico$/, 'Histórico dos hábitos'],
  [/^\/habitos\/[^/]+$/, 'Hábito'],
  [/^\/calendario$/, 'Calendário'],
  [/^\/capacidade$/, 'Capacidade'],
  [/^\/historico$/, 'Histórico'],
  [/^\/revisao$/, 'Revisão da semana'],
  [/^\/tags$/, 'Tags'],
  [/^\/sugestoes$/, 'Sugestões'],
  [/^\/perfil$/, 'Perfil'],
  [/^\/perfil\/conta$/, 'Conta'],
  [/^\/perfil\/seguranca$/, 'Segurança'],
  [/^\/perfil\/aparencia$/, 'Aparência'],
  [/^\/perfil\/xp$/, 'Progresso e XP'],
  [/^\/perfil\/dados$/, 'Seus dados'],
  [/^\/perfil\/integracoes$/, 'Integrações'],
  [/^\/perfil\/integracoes\/github$/, 'GitHub'],
  [/^\/perfil\/integracoes\/google$/, 'Google Calendar'],
  [/^\/perfil\/integracoes\/notion$/, 'Notion'],
  [/^\/perfil\/integracoes\/slack$/, 'Slack'],
  [/^\/perfil\/integracoes\/mcp$/, 'MCP'],
  [/^\/perfil\/integracoes\/github\/retorno$/, 'Conectando o GitHub'],
  [/^\/ajuda$/, 'Ajuda'],
  [/^\/privacidade$/, 'Privacidade'],
  [/^\/termos$/, 'Termos de uso'],
  [/^\/login$/, 'Login'],
  [/^\/cadastro$/, 'Cadastro'],
  [/^\/esqueci-senha$/, 'Esqueci a senha'],
  [/^\/redefinir-senha$/, 'Redefinir senha'],
  [/^\/confirmar-email$/, 'Confirmar e-mail'],
]

/** Nome curto da página por pathname (ex.: "Tarefas"); `null` se a rota não é conhecida. */
export function rotuloPorRota(pathname: string): string | null {
  return ROTULOS.find(([padrao]) => padrao.test(pathname))?.[1] ?? null
}

/**
 * Título da aba por pathname (rotas protegidas e auth pública).
 * Ex.: "Tarefas · Controle de Rotina"
 */
export function tituloPorRota(pathname: string): string {
  if (pathname === '/ajuda') {
    return 'Ajuda — Rotina'
  }
  const rotulo = rotuloPorRota(pathname)
  return rotulo ? `${rotulo} · ${SUFIXO}` : SUFIXO
}
