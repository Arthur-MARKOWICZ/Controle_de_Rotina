import { useState, type FormEvent } from 'react'

import { InlineAlert } from '../feedback/InlineAlert'
import {
  desativarOcupacaoGoogle,
  salvarOcupacaoGoogle,
  type StatusIntegracaoGoogle,
} from './integracaoGoogleApi'

type Props = {
  status: StatusIntegracaoGoogle
  conectando: boolean
  onAutorizar: () => void
  onStatus: (status: StatusIntegracaoGoogle) => void
}

/** "Descontar compromissos": autorizar a leitura ou configurar a janela diária. */
export function DescontoCompromissos({ status, conectando, onAutorizar, onStatus }: Props) {
  const [inicio, setInicio] = useState(status.janelaOcupacao?.inicio ?? '18:00')
  const [fim, setFim] = useState(status.janelaOcupacao?.fim ?? '23:00')
  const [erro, setErro] = useState<string | null>(null)
  const [ocupado, setOcupado] = useState(false)

  async function executar(acao: () => Promise<StatusIntegracaoGoogle>) {
    setOcupado(true)
    setErro(null)
    try {
      onStatus(await acao())
    } catch (error) {
      setErro(error instanceof Error && error.message ? error.message : 'Não foi possível concluir a ação.')
    } finally {
      setOcupado(false)
    }
  }

  function salvar(event: FormEvent) {
    event.preventDefault()
    // "HH:mm" compara como texto.
    if (!inicio || !fim || fim <= inicio) {
      setErro('O fim precisa ser depois do início.')
      return
    }
    void executar(() => salvarOcupacaoGoogle(inicio, fim))
  }

  return (
    <div className="integracao-card__desconto">
      <h3 className="integracao-card__subtitulo">Descontar compromissos</h3>
      <p className="integracao-card__status">
        O app lê os horários dos próximos 30 dias da agenda principal e guarda só o total por dia dentro da
        janela.
      </p>
      {status.permissaoAgenda ? (
        <form className="integracao-card__acoes" onSubmit={salvar} noValidate>
          <label>
            Início <input type="time" value={inicio} onChange={(e) => setInicio(e.target.value)} />
          </label>
          <label>
            Fim <input type="time" value={fim} onChange={(e) => setFim(e.target.value)} />
          </label>
          <button type="submit" className="btn btn--secondary" disabled={ocupado}>
            Salvar
          </button>
        </form>
      ) : (
        <div className="integracao-card__acoes">
          <button type="button" className="btn btn--secondary" onClick={onAutorizar} disabled={conectando}>
            {conectando ? 'Abrindo o Google…' : 'Autorizar leitura da agenda'}
          </button>
        </div>
      )}
      {status.janelaOcupacao ? (
        <div className="integracao-card__acoes">
          <p className="integracao-card__status">
            {status.permissaoAgenda ? 'Desconto ativo' : 'Desconto parado por falta de permissão,'} das{' '}
            {status.janelaOcupacao.inicio} às {status.janelaOcupacao.fim}.
          </p>
          <button
            type="button"
            className="btn btn--ghost"
            disabled={ocupado}
            onClick={() =>
              void executar(async () => {
                await desativarOcupacaoGoogle()
                return { ...status, janelaOcupacao: null }
              })
            }
          >
            Desativar desconto
          </button>
        </div>
      ) : null}
      {erro ? <InlineAlert>{erro}</InlineAlert> : null}
    </div>
  )
}
