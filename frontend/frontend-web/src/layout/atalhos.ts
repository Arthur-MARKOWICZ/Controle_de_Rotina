/** Destinos do chord `G` + letra (Plano / Tarefas / Projetos / Objetivos / Capacidade / Histórico). */
export const ATALHOS_GO: Record<string, string> = {
  h: '/plano',
  t: '/tarefas',
  p: '/projetos',
  o: '/objetivos',
  c: '/capacidade',
  i: '/historico',
}

export const LISTA_ATALHOS_AJUDA: { teclas: string; descricao: string }[] = [
  { teclas: 'N', descricao: 'Nova tarefa (inline em Tarefas; quick add nas demais)' },
  { teclas: 'G H', descricao: 'Ir para Plano' },
  { teclas: 'G T', descricao: 'Ir para Tarefas' },
  { teclas: 'G P', descricao: 'Ir para Projetos' },
  { teclas: 'G O', descricao: 'Ir para Objetivos' },
  { teclas: 'G C', descricao: 'Ir para Capacidade' },
  { teclas: 'G I', descricao: 'Ir para Histórico' },
  { teclas: 'Ctrl+K', descricao: 'Buscar e executar comandos (Cmd+K no Mac)' },
  { teclas: '?', descricao: 'Abrir esta ajuda' },
  { teclas: 'Ctrl+A', descricao: 'Selecionar as tarefas visíveis da página (Cmd+A no Mac)' },
  { teclas: 'Esc', descricao: 'Limpar a seleção de tarefas (não fecha diálogo aberto)' },
]

export function focoEmCampoEditavel(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) {
    return false
  }
  const tag = target.tagName
  if (tag === 'TEXTAREA' || tag === 'SELECT') {
    return true
  }
  if (tag === 'INPUT') {
    const tipo = (target as HTMLInputElement).type
    return tipo !== 'checkbox' && tipo !== 'radio' && tipo !== 'button' && tipo !== 'submit'
  }
  return Boolean(target.isContentEditable)
}

export function rotaPorAtalhoGo(letra: string): string | null {
  return ATALHOS_GO[letra.toLowerCase()] ?? null
}
