const formatarDataHora = (iso: string) =>
  new Date(iso).toLocaleString('pt-BR', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })

export function nomeDispositivo(dispositivo: string | null | undefined): string {
  return dispositivo?.trim() ? dispositivo : 'Dispositivo não identificado'
}

export function textoEntrouEm(iso: string): string {
  return `Entrou em ${formatarDataHora(iso)}`
}

/** Última renovação sem falsa precisão (spec ui-sessoes-ativas). */
export function textoUltimaRenovacao(iso: string | null | undefined, agora = Date.now()): string {
  if (!iso) {
    return 'Última renovação: não registrada'
  }
  const diffMs = Math.max(0, agora - new Date(iso).getTime())
  const minutos = Math.floor(diffMs / 60_000)
  if (minutos < 15) {
    return 'Última renovação: há menos de 15 min'
  }
  if (minutos < 60) {
    return `Última renovação: há ${minutos} min`
  }
  const horas = Math.floor(minutos / 60)
  if (horas < 24) {
    return `Última renovação: há ${horas} h`
  }
  return `Última renovação: ${formatarDataHora(iso)}`
}

export function mensagemEncerrarTodas(quantidade: number): string {
  const inicio =
    quantidade === 1 ? 'A outra sessão será encerrada.' : `As outras ${quantidade} sessões serão encerradas.`
  return `${inicio} Este dispositivo continua conectado. O acesso nos outros dispositivos termina em até 15 minutos. Os agentes MCP conectados não são afetados.`
}
