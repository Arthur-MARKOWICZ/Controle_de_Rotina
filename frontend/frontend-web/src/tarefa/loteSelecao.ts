export function idsVisiveisDaLista(
  topo: { id: string }[],
  filhosPorPai: Record<string, { id: string }[]>,
  expandidos: Set<string>,
): string[] {
  const ids: string[] = []
  for (const tarefa of topo) {
    ids.push(tarefa.id)
    if (expandidos.has(tarefa.id)) {
      for (const filho of filhosPorPai[tarefa.id] ?? []) {
        ids.push(filho.id)
      }
    }
  }
  return ids
}

export function intervaloDeIds(ids: string[], ancora: string, alvo: string): string[] {
  const i = ids.indexOf(ancora)
  const j = ids.indexOf(alvo)
  if (i < 0 || j < 0) {
    return [alvo]
  }
  const [de, ate] = i < j ? [i, j] : [j, i]
  return ids.slice(de, ate + 1)
}

export function contarAfetadasExclusao(
  selecionadas: { id: string; temFilhos?: boolean; parentId?: string | null }[],
  filhosPorPai: Record<string, { id: string }[]>,
): number {
  const ids = new Set(selecionadas.map((t) => t.id))
  let extra = 0
  for (const tarefa of selecionadas) {
    if (!tarefa.temFilhos) {
      continue
    }
    for (const filho of filhosPorPai[tarefa.id] ?? []) {
      if (!ids.has(filho.id)) {
        extra += 1
        ids.add(filho.id)
      }
    }
  }
  return ids.size
}
