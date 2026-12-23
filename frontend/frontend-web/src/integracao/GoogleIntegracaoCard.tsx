import { CalendarBlankIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useRef, useState } from 'react'

import { InlineAlert } from '../feedback/InlineAlert'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import { DescontoCompromissos } from './DescontoCompromissos'
import {
  buscarStatusGoogle,
  desconectarGoogle,
  pedirUrlConsentimentoGoogle,
  type StatusIntegracaoGoogle,
} from './integracaoGoogleApi'
import { irParaUrlExterna } from './navegacaoExterna'

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; status: StatusIntegracaoGoogle }

function mensagemDe(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback
}

/** Card do Google Calendar em /perfil/integracoes: status, conectar/reconectar e desconectar. */
export function GoogleIntegracaoCard() {
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })
  const [erroAcao, setErroAcao] = useState<string | null>(null)
  const [conectando, setConectando] = useState(false)
  const [desconectando, setDesconectando] = useState(false)
  const conectandoRef = useRef(false)
  const { confirm, dialog } = useConfirmDialog()

  const carregar = useCallback(async () => {
    setEstado({ tipo: 'carregando' })
    try {
      setEstado({ tipo: 'pronto', status: await buscarStatusGoogle() })
    } catch (error) {
      setEstado({
        tipo: 'erro',
        mensagem: mensagemDe(error, 'Não foi possível carregar a integração com o Google Calendar.'),
      })
    }
  }, [])

  useEffect(() => {
    void carregar()
  }, [carregar])

  async function conectar(lerAgenda = false) {
    if (conectandoRef.current) {
      return
    }
    conectandoRef.current = true
    setConectando(true)
    setErroAcao(null)
    try {
      irParaUrlExterna(await (lerAgenda ? pedirUrlConsentimentoGoogle(true) : pedirUrlConsentimentoGoogle()))
    } catch (error) {
      setErroAcao(mensagemDe(error, 'Não foi possível iniciar a conexão com o Google.'))
      conectandoRef.current = false
      setConectando(false)
    }
  }

  async function desconectar() {
    const confirmado = await confirm({
      title: 'Desconectar o Google Calendar?',
      message: 'O calendário "Controle de Rotina" será apagado no Google, com todos os eventos dele.',
      confirmLabel: 'Desconectar',
    })
    if (!confirmado) {
      return
    }
    setDesconectando(true)
    setErroAcao(null)
    try {
      await desconectarGoogle()
      setEstado((atual) =>
        atual.tipo === 'pronto'
          ? {
              tipo: 'pronto',
              status: {
                ...atual.status,
                conectado: false,
                situacao: null,
                conectadoEm: null,
                permissaoAgenda: false,
                janelaOcupacao: null,
              },
            }
          : atual,
      )
    } catch (error) {
      setErroAcao(mensagemDe(error, 'Não foi possível desconectar o Google.'))
    } finally {
      setDesconectando(false)
    }
  }

  const status = estado.tipo === 'pronto' ? estado.status : null
  const revogada = status?.conectado === true && status.situacao === 'REVOGADA'

  const botaoConectar = (rotulo: string, primario: boolean) => (
    <button
      type="button"
      className={primario ? 'btn btn--primary' : 'btn btn--secondary'}
      onClick={() => void conectar()}
      disabled={conectando}
      aria-busy={conectando}
    >
      {conectando ? 'Abrindo o Google…' : rotulo}
    </button>
  )

  const botaoDesconectar = (
    <button
      type="button"
      className="btn btn--ghost btn--danger"
      onClick={() => void desconectar()}
      disabled={desconectando}
      aria-busy={desconectando}
    >
      {desconectando ? 'Desconectando…' : 'Desconectar'}
    </button>
  )

  return (
    <section className="card integracao-card" aria-labelledby="integracao-google-titulo" aria-busy={estado.tipo === 'carregando'}>
      <header className="integracao-card__header">
        <CalendarBlankIcon aria-hidden size={28} />
        <div>
          <h2 id="integracao-google-titulo" className="integracao-card__titulo">
            Google Calendar
          </h2>
          <p className="integracao-card__descricao">
            Mostre suas tarefas com prazo num calendário &quot;Controle de Rotina&quot; no Google.
          </p>
        </div>
      </header>

      {estado.tipo === 'carregando' ? <p className="integracao-card__status">Carregando…</p> : null}

      {estado.tipo === 'erro' ? (
        <div className="integracao-card__acoes">
          <InlineAlert>{estado.mensagem}</InlineAlert>
          <button type="button" className="btn btn--secondary" onClick={() => void carregar()}>
            Tentar de novo
          </button>
        </div>
      ) : null}

      {status && !status.disponivel && !status.conectado ? (
        <InlineAlert tone="info">A integração com o Google Calendar não está disponível neste servidor.</InlineAlert>
      ) : null}

      {status && status.disponivel && !status.conectado ? (
        <div className="integracao-card__acoes">
          <p className="integracao-card__status">
            Só o <strong>título</strong> e a data das tarefas com prazo são enviados ao Google.
          </p>
          {botaoConectar('Conectar', true)}
        </div>
      ) : null}

      {status?.conectado && !revogada ? (
        <div className="integracao-card__acoes">
          <p className="integracao-card__status">Conectado</p>
          {botaoDesconectar}
        </div>
      ) : null}

      {status?.disponivel && status.conectado && !revogada ? (
        <DescontoCompromissos
          status={status}
          conectando={conectando}
          onAutorizar={() => void conectar(true)}
          onStatus={(novo) => setEstado({ tipo: 'pronto', status: novo })}
        />
      ) : null}

      {revogada ? (
        <div className="integracao-card__acoes">
          <InlineAlert>O acesso ao Google foi revogado. Reconecte para voltar a sincronizar.</InlineAlert>
          {botaoConectar('Reconectar', true)}
          {botaoDesconectar}
        </div>
      ) : null}

      {erroAcao ? <InlineAlert>{erroAcao}</InlineAlert> : null}
      {dialog}
    </section>
  )
}
