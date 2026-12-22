import { SlackLogoIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useState, type FormEvent } from 'react'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import {
  buscarStatusSlack,
  desconectarSlack,
  pedirUrlAutorizacaoSlack,
  salvarDestinoSlack,
  type StatusIntegracaoSlack,
} from './integracaoSlackApi'
import { irParaUrlExterna } from './navegacaoExterna'
import exemplo from './slackResumoExemplo.txt?raw'

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; status: StatusIntegracaoSlack }

function mensagemDe(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback
}

function explicarErroEnvio(erro: string, canal: string | null): string {
  const destino = canal ?? 'a mensagem direta'
  switch (erro) {
    case 'not_in_channel':
      return `O último resumo não chegou: o bot não está em ${destino}. Digite /invite @Rotina nesse canal e salve de novo.`
    case 'channel_not_found':
      return `O último resumo não chegou: ${destino} não foi encontrado. Confira o destino e salve de novo.`
    case 'is_archived':
      return `O último resumo não chegou: ${destino} está arquivado. Escolha outro destino e salve.`
    default:
      return 'O último resumo não chegou por uma falha no envio e não será reenviado. Salve o destino para testar de novo.'
  }
}

/** O texto de exemplo é o mesmo que um teste do backend exige do formatador. */
function ExemploMensagem({ legenda }: { legenda: string }) {
  return (
    <figure className="integracao-slack__exemplo" data-testid="slack-exemplo">
      <figcaption>{legenda}</figcaption>
      <div className="integracao-slack__mensagem">
        {exemplo.split('\n').map((linha) => (
          <span key={linha}>{linha.replace(/^[*_]|[*_]$/g, '')}</span>
        ))}
      </div>
    </figure>
  )
}

/** Card do Slack em /perfil/integracoes: controles ao lado do exemplo da mensagem. */
export function SlackIntegracaoCard() {
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })
  const [noCanal, setNoCanal] = useState(false)
  const [canal, setCanal] = useState('')
  const [erroAcao, setErroAcao] = useState<string | null>(null)
  const [enviado, setEnviado] = useState(false)
  const [ocupado, setOcupado] = useState<'conectar' | 'salvar' | 'desconectar' | null>(null)
  const { confirm, dialog } = useConfirmDialog()

  const mostrar = useCallback((status: StatusIntegracaoSlack) => {
    setEstado({ tipo: 'pronto', status })
    setNoCanal(status.canal !== null)
    setCanal(status.canal ?? '')
  }, [])

  const carregar = useCallback(async () => {
    setEstado({ tipo: 'carregando' })
    try {
      mostrar(await buscarStatusSlack())
    } catch (error) {
      setEstado({ tipo: 'erro', mensagem: mensagemDe(error, 'Não foi possível carregar a integração com o Slack.') })
    }
  }, [mostrar])

  useEffect(() => {
    void carregar()
  }, [carregar])

  const status = estado.tipo === 'pronto' ? estado.status : null
  const revogada = status?.conectado === true && status.situacao === 'REVOGADA'
  const destino = status?.canal ?? 'mensagem direta'

  function limparAvisos() {
    setErroAcao(null)
    setEnviado(false)
  }

  async function conectar() {
    setOcupado('conectar')
    limparAvisos()
    try {
      irParaUrlExterna(await pedirUrlAutorizacaoSlack())
    } catch (error) {
      setErroAcao(mensagemDe(error, 'Não foi possível iniciar a conexão com o Slack.'))
      setOcupado(null)
    }
  }

  async function salvar(event: FormEvent) {
    event.preventDefault()
    setOcupado('salvar')
    limparAvisos()
    try {
      mostrar(await salvarDestinoSlack(noCanal ? canal.trim() : null))
      setEnviado(true)
    } catch (error) {
      if (error instanceof ApiError && error.title === 'Acesso ao Slack revogado' && status) {
        setEstado({ tipo: 'pronto', status: { ...status, situacao: 'REVOGADA' } })
      } else {
        setErroAcao(mensagemDe(error, 'Não foi possível salvar o destino.'))
      }
    } finally {
      setOcupado(null)
    }
  }

  async function desconectar() {
    const confirmado = await confirm({
      title: 'Desconectar o Slack?',
      message:
        'O resumo do dia deixa de ser enviado. O app continua instalado no seu workspace; você pode removê-lo lá.',
      confirmLabel: 'Desconectar',
    })
    if (!confirmado || !status) {
      return
    }
    setOcupado('desconectar')
    limparAvisos()
    try {
      await desconectarSlack()
      mostrar({ ...status, conectado: false, situacao: null, canal: null, erroEnvio: null, conectadoEm: null })
    } catch (error) {
      setErroAcao(mensagemDe(error, 'Não foi possível desconectar o Slack.'))
    } finally {
      setOcupado(null)
    }
  }

  const botaoConectar = (rotulo: string) => (
    <button
      type="button"
      className="btn btn--primary"
      onClick={() => void conectar()}
      disabled={ocupado !== null}
      aria-busy={ocupado === 'conectar'}
    >
      {ocupado === 'conectar' ? 'Abrindo o Slack…' : rotulo}
    </button>
  )

  const botaoDesconectar = (
    <button
      type="button"
      className="btn btn--ghost btn--danger"
      onClick={() => void desconectar()}
      disabled={ocupado !== null}
      aria-busy={ocupado === 'desconectar'}
    >
      {ocupado === 'desconectar' ? 'Desconectando…' : 'Desconectar'}
    </button>
  )

  let controles = null
  if (status && !status.conectado) {
    controles = status.disponivel ? (
      <div className="integracao-card__acoes">{botaoConectar('Conectar')}</div>
    ) : (
      <InlineAlert tone="info">A integração com o Slack não está disponível neste servidor.</InlineAlert>
    )
  } else if (revogada) {
    controles = (
      <div className="integracao-card__acoes">
        <InlineAlert>O acesso ao Slack foi revogado. Reconecte para voltar a receber o resumo.</InlineAlert>
        {botaoConectar('Reconectar')}
        {botaoDesconectar}
      </div>
    )
  } else if (status) {
    controles = (
      <form className="integracao-slack__controles" onSubmit={(event) => void salvar(event)}>
        <p className="integracao-card__status">
          Destino atual: <strong>{destino}</strong>
        </p>
        {status.erroEnvio ? <InlineAlert>{explicarErroEnvio(status.erroEnvio, status.canal)}</InlineAlert> : null}
        <fieldset className="integracao-slack__destino">
          <legend>Onde receber</legend>
          <label>
            <input type="radio" name="slack-destino" checked={!noCanal} onChange={() => setNoCanal(false)} />
            Mensagem direta para mim
          </label>
          <label>
            <input type="radio" name="slack-destino" checked={noCanal} onChange={() => setNoCanal(true)} />
            Em um canal
          </label>
        </fieldset>
        {noCanal ? (
          <div className="field">
            <label htmlFor="slack-canal">Canal</label>
            <input
              id="slack-canal"
              type="text"
              autoCapitalize="none"
              value={canal}
              onChange={(event) => setCanal(event.target.value)}
              placeholder="nome ou ID do canal"
              aria-describedby="slack-canal-ajuda"
            />
            <p id="slack-canal-ajuda" className="field-hint">
              Antes de salvar, convide o bot no canal: /invite @Rotina
            </p>
          </div>
        ) : null}
        {erroAcao ? <InlineAlert>{erroAcao}</InlineAlert> : null}
        {enviado ? <InlineAlert tone="success">Mensagem de teste enviada.</InlineAlert> : null}
        <div className="integracao-card__acoes">
          <button type="submit" className="btn btn--primary" disabled={ocupado !== null} aria-busy={ocupado === 'salvar'}>
            Salvar e enviar teste
          </button>
          {botaoDesconectar}
        </div>
      </form>
    )
  }

  const formulario = status?.conectado === true && !revogada

  return (
    <section
      className="card integracao-card"
      aria-labelledby="integracao-slack-titulo"
      aria-busy={estado.tipo === 'carregando'}
    >
      <header className="integracao-card__header">
        <SlackLogoIcon aria-hidden size={28} />
        <div>
          <h2 id="integracao-slack-titulo" className="integracao-card__titulo">
            Slack
          </h2>
          <p className="integracao-card__descricao">Receba o resumo do dia no Slack, às 07:00.</p>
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

      {status ? (
        <div className="integracao-slack">
          <div className="integracao-slack__controles">
            {controles}
            {!formulario && erroAcao ? <InlineAlert>{erroAcao}</InlineAlert> : null}
            <p className="field-hint">Os títulos e durações do plano são enviados ao Slack.</p>
          </div>
          <ExemploMensagem
            legenda={`Exemplo do que chega ${formulario ? `em ${status.canal ?? 'sua mensagem direta'}` : 'no Slack'}`}
          />
        </div>
      ) : null}
      {dialog}
    </section>
  )
}
