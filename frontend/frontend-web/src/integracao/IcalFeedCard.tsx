import { CalendarDotsIcon } from '@phosphor-icons/react'
import { useCallback, useEffect, useState, type FormEvent } from 'react'

import { InlineAlert } from '../feedback/InlineAlert'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import {
  buscarStatusIcalFeed,
  configurarIcalFeed,
  desativarIcalFeed,
  gerarIcalFeed,
  type StatusIcalFeed,
} from './icalFeedApi'

type Estado =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; status: StatusIcalFeed }

function mensagemDe(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback
}

/** Card do feed iCal em /perfil/integracoes. */
export function IcalFeedCard() {
  const [estado, setEstado] = useState<Estado>({ tipo: 'carregando' })
  const [url, setUrl] = useState<string | null>(null)
  const [horario, setHorario] = useState('')
  const [copiado, setCopiado] = useState(false)
  const [erroAcao, setErroAcao] = useState<string | null>(null)
  const [ocupado, setOcupado] = useState<'gerar' | 'salvar' | 'desativar' | null>(null)
  const { confirm, dialog } = useConfirmDialog()

  const mostrar = useCallback((status: StatusIcalFeed) => {
    setEstado({ tipo: 'pronto', status })
    setHorario(status.inicioDia ?? '')
  }, [])

  const carregar = useCallback(async () => {
    setEstado({ tipo: 'carregando' })
    try {
      mostrar(await buscarStatusIcalFeed())
    } catch (error) {
      setEstado({ tipo: 'erro', mensagem: mensagemDe(error, 'Não foi possível carregar o feed do calendário.') })
    }
  }, [mostrar])

  useEffect(() => {
    void carregar()
  }, [carregar])

  const status = estado.tipo === 'pronto' ? estado.status : null

  async function executar(acao: 'gerar' | 'salvar' | 'desativar', fallback: string, chamada: () => Promise<void>) {
    setOcupado(acao)
    setErroAcao(null)
    try {
      await chamada()
    } catch (error) {
      setErroAcao(mensagemDe(error, fallback))
    } finally {
      setOcupado(null)
    }
  }

  async function gerar(atual: StatusIcalFeed) {
    if (atual.ativo) {
      const confirmado = await confirm({
        title: 'Gerar uma nova URL?',
        message: 'A URL atual para de funcionar. Os calendários que a assinam precisam receber a nova.',
        confirmLabel: 'Gerar nova URL',
      })
      if (!confirmado) {
        return
      }
    }
    await executar('gerar', 'Não foi possível gerar a URL.', async () => {
      setUrl(await gerarIcalFeed())
      setCopiado(false)
      setEstado({ tipo: 'pronto', status: { ...atual, ativo: true } })
    })
  }

  async function copiar(texto: string) {
    setErroAcao(null)
    try {
      await navigator.clipboard.writeText(texto)
      setCopiado(true)
    } catch {
      setErroAcao('Não foi possível copiar. Selecione e copie manualmente.')
    }
  }

  async function salvar(event: FormEvent) {
    event.preventDefault()
    await executar('salvar', 'Não foi possível salvar o horário.', async () => {
      mostrar(await configurarIcalFeed(horario || null))
    })
  }

  async function desativar() {
    const confirmado = await confirm({
      title: 'Desativar o feed?',
      message: 'A URL para de funcionar e os calendários que a assinam deixam de receber o plano.',
      confirmLabel: 'Desativar',
    })
    if (!confirmado) {
      return
    }
    await executar('desativar', 'Não foi possível desativar o feed.', async () => {
      await desativarIcalFeed()
      setUrl(null)
      mostrar({ ativo: false, inicioDia: null, criadoEm: null })
    })
  }

  return (
    <section
      className="card integracao-card"
      aria-labelledby="integracao-ical-titulo"
      aria-busy={estado.tipo === 'carregando'}
    >
      <header className="integracao-card__header">
        <CalendarDotsIcon aria-hidden size={28} />
        <div>
          <h2 id="integracao-ical-titulo" className="integracao-card__titulo">
            Calendário (iCal)
          </h2>
          <p className="integracao-card__descricao">
            Veja o plano aprovado e os prazos no Outlook, Apple Calendar ou Thunderbird. O app de calendário pode levar
            algumas horas para atualizar. Trocar ou redefinir a senha desativa o feed.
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

      {url ? (
        <div className="field">
          <label htmlFor="ical-url">URL do feed</label>
          <input id="ical-url" type="text" readOnly value={url} onFocus={(event) => event.target.select()} />
          <p className="field-hint">
            Copie agora: ela não será mostrada de novo. Quem tiver esta URL vê o seu plano.
          </p>
          <div className="integracao-card__acoes">
            <button type="button" className="btn btn--secondary" onClick={() => void copiar(url)}>
              {copiado ? 'Copiado' : 'Copiar'}
            </button>
          </div>
        </div>
      ) : null}

      {status?.ativo ? (
        <form className="field" onSubmit={(event) => void salvar(event)}>
          <label htmlFor="ical-inicio">Começar o dia às</label>
          <input
            id="ical-inicio"
            type="time"
            value={horario}
            onChange={(event) => setHorario(event.target.value)}
            aria-describedby="ical-inicio-ajuda"
          />
          <p id="ical-inicio-ajuda" className="field-hint">
            Opcional. Vazio: cada bloco aparece como evento de dia inteiro.
          </p>
          <div className="integracao-card__acoes">
            <button type="submit" className="btn btn--primary" disabled={ocupado !== null} aria-busy={ocupado === 'salvar'}>
              Salvar horário
            </button>
          </div>
        </form>
      ) : null}

      {erroAcao ? <InlineAlert>{erroAcao}</InlineAlert> : null}

      {status ? (
        <div className="integracao-card__acoes">
          <button
            type="button"
            className={status.ativo ? 'btn btn--secondary' : 'btn btn--primary'}
            onClick={() => void gerar(status)}
            disabled={ocupado !== null}
            aria-busy={ocupado === 'gerar'}
          >
            {status.ativo ? 'Gerar nova URL' : 'Gerar URL'}
          </button>
          {status.ativo ? (
            <button
              type="button"
              className="btn btn--ghost btn--danger"
              onClick={() => void desativar()}
              disabled={ocupado !== null}
              aria-busy={ocupado === 'desativar'}
            >
              Desativar
            </button>
          ) : null}
        </div>
      ) : null}
      {dialog}
    </section>
  )
}
