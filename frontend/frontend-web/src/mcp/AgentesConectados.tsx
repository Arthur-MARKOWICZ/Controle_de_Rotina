import { useCallback, useEffect, useState } from 'react'

import { ConfirmDialog } from '../feedback/ConfirmDialog'
import { InlineAlert } from '../feedback/InlineAlert'
import { listarAgentes, revogarAgente, type AgenteConectado } from './dispositivoApi'

const mensagem = (error: unknown, fallback: string) => (error instanceof Error ? error.message : fallback)

const formatarData = (iso: string) =>
  new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

/** Agentes MCP conectados à conta, com revogação confirmada. `onContagem` avisa o total a cada mudança. */
export function AgentesConectados({ onContagem }: { onContagem?: (total: number) => void }) {
  const [agentes, setAgentes] = useState<AgenteConectado[] | null>(null)
  const [erro, setErro] = useState<string | null>(null)
  const [alvo, setAlvo] = useState<AgenteConectado | null>(null)

  useEffect(() => {
    let ativo = true
    listarAgentes().then(
      (lista) => ativo && setAgentes(lista),
      (error: unknown) => ativo && setErro(mensagem(error, 'Não foi possível carregar os agentes.')),
    )
    return () => {
      ativo = false
    }
  }, [])

  useEffect(() => {
    if (agentes) {
      onContagem?.(agentes.length)
    }
  }, [agentes, onContagem])

  const revogar = useCallback(async () => {
    if (!alvo) {
      return
    }
    const { id } = alvo
    setAlvo(null)
    try {
      await revogarAgente(id)
      setAgentes((atual) => atual?.filter((a) => a.id !== id) ?? null)
      setErro(null)
    } catch (error) {
      setErro(mensagem(error, 'Não foi possível revogar o agente.'))
    }
  }, [alvo])

  return (
    <section className="card mcp-agentes" aria-labelledby="mcp-agentes-titulo">
      <h2 id="mcp-agentes-titulo" className="integracao-card__titulo">
        Agentes conectados
      </h2>
      {erro ? <InlineAlert>{erro}</InlineAlert> : null}
      {agentes?.length === 0 ? <p>Nenhum agente conectado</p> : null}
      <ul className="mcp-agentes__lista">
        {agentes?.map((agente) => (
          <li key={agente.id} className="mcp-agentes__item">
            <div>
              <strong>{agente.rotulo}</strong>
              <p className="mcp-agentes__uso">
                {agente.ultimoUsoEm ? `Último uso: ${formatarData(agente.ultimoUsoEm)}` : 'Ainda não usado'}
              </p>
            </div>
            <button type="button" className="btn btn--ghost btn--danger" onClick={() => setAlvo(agente)}>
              Revogar
            </button>
          </li>
        ))}
      </ul>
      <ConfirmDialog
        open={alvo !== null}
        title="Revogar agente"
        message={`${alvo?.rotulo ?? 'O agente'} perderá o acesso à sua conta. O acesso já emitido vale por até 15 minutos.`}
        confirmLabel="Revogar"
        cancelLabel="Cancelar"
        onConfirm={() => void revogar()}
        onCancel={() => setAlvo(null)}
      />
    </section>
  )
}
