import { useEffect } from 'react'

import { ultimaSaida } from '../auth/session/tokenStore'
import { listarExecucoes, tituloDoItemExecucao } from '../execucao/api/execucaoApi'
import { dataHojeIso } from '../planner/data'
import { blocosParaAvisar } from './blocosParaAvisar'
import { avisoAtivo, suportaNotificacao } from './preferenciaAviso'

const CHAVE_AVISADOS = 'aviso-bloco-avisados'
const INTERVALO_MS = 60_000

function lerAvisados(data: string): Set<string> {
  try {
    const salvo = JSON.parse(localStorage.getItem(CHAVE_AVISADOS) ?? 'null')
    return new Set(salvo?.data === data ? salvo.ids : [])
  } catch {
    return new Set()
  }
}

function gravarAvisados(data: string, ids: string[]): void {
  localStorage.setItem(CHAVE_AVISADOS, JSON.stringify({ data, ids }))
}

/** Com o app aberto, notifica o início de cada bloco do plano aprovado de hoje. */
export function useAvisoBloco(): void {
  useEffect(() => {
    let desmontado = false
    const saidaAoMontar = ultimaSaida()
    // Saiu da conta nesta ou em outra aba: esta sessão não avisa mais.
    const encerrado = () => desmontado || ultimaSaida() !== saidaAoMontar

    async function checar() {
      if (encerrado() || !avisoAtivo()) return
      try {
        const agora = new Date()
        const data = dataHojeIso(agora)
        const { itens } = await listarExecucoes(data)
        const registro = await navigator.serviceWorker.ready
        if (encerrado()) return
        // Sem await entre ler e gravar: é o que impede duas abas de avisarem o mesmo bloco.
        const avisados = lerAvisados(data)
        const novos = blocosParaAvisar(itens, agora, avisados)
        if (novos.length === 0) return
        const pendentes = new Set(novos.map((item) => item.bloco.id))
        gravarAvisados(data, [...avisados, ...pendentes])
        try {
          for (const item of novos) {
            if (encerrado()) return
            await registro.showNotification(tituloDoItemExecucao(item), {
              body: `${item.bloco.horaInicio!.slice(0, 5)} · ${item.bloco.duracaoMinutos} min`,
              tag: item.bloco.id,
              icon: '/icon-192.png',
              data: { url: '/plano' },
            })
            pendentes.delete(item.bloco.id)
          }
        } finally {
          // O que não chegou a ser exibido volta a valer para a próxima checagem.
          if (pendentes.size > 0) {
            gravarAvisados(data, [...lerAvisados(data)].filter((id) => !pendentes.has(id)))
          }
        }
      } catch {
        // Aviso é acessório: falha não aparece na tela e a próxima checagem tenta de novo.
      }
    }

    const aoMudarVisibilidade = () => {
      if (document.visibilityState === 'visible') void checar()
    }

    void checar()
    const timer = setInterval(() => void checar(), INTERVALO_MS)
    document.addEventListener('visibilitychange', aoMudarVisibilidade)

    return () => {
      desmontado = true
      clearInterval(timer)
      document.removeEventListener('visibilitychange', aoMudarVisibilidade)
      if (!suportaNotificacao()) return
      void navigator.serviceWorker
        .getRegistration()
        .then(async (registro) => {
          for (const notificacao of (await registro?.getNotifications()) ?? []) notificacao.close()
        })
        .catch(() => {})
    }
  }, [])
}
