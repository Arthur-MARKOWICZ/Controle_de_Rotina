import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import { PageHeader } from '../layout/PageHeader'
import { AgentesConectados } from './AgentesConectados'
import {
  aprovarAutorizacao,
  consultarAutorizacao,
  negarAutorizacao,
  type AutorizacaoDispositivo,
} from './dispositivoApi'

/** Maiúsculas, sem espaços/hífen e, com 8 caracteres, no formato XXXX-XXXX. */
function normalizarCodigo(texto: string): string {
  const limpo = texto.replace(/[\s-]/g, '').toUpperCase()
  return limpo.length === 8 ? `${limpo.slice(0, 4)}-${limpo.slice(4)}` : limpo
}

function mensagemDeErro(error: unknown): string {
  if (error instanceof ApiError && error.status === 404) {
    return 'Código não encontrado ou expirado. Rode o comando de novo no terminal.'
  }
  if (error instanceof ApiError && error.status === 409) {
    return 'Este código já foi usado.'
  }
  return 'Não foi possível falar com o servidor.'
}

function horaDoPedido(iso: string): string {
  return new Date(iso).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })
}

type Resultado = 'autorizado' | 'negado' | null

/** /mcp/autorizar: o usuário logado confere o código do terminal e autoriza ou nega o agente. */
export function McpAutorizarPage() {
  const [params] = useSearchParams()
  const codigoDaUrl = normalizarCodigo(params.get('codigo') ?? '')
  const [campo, setCampo] = useState(params.get('codigo') ?? '')
  const [codigo, setCodigo] = useState(codigoDaUrl)
  const [autorizacao, setAutorizacao] = useState<AutorizacaoDispositivo | null>(null)
  const [erro, setErro] = useState<string | null>(null)
  const [resultado, setResultado] = useState<Resultado>(null)
  const [enviando, setEnviando] = useState(false)
  const [versaoLista, setVersaoLista] = useState(0)
  const emVoo = useRef(false)

  useEffect(() => {
    if (!codigo) {
      return
    }
    let ativo = true
    setErro(null)
    consultarAutorizacao(codigo).then(
      (dados) => ativo && setAutorizacao(dados),
      (error: unknown) => {
        if (ativo) {
          setAutorizacao(null)
          setErro(mensagemDeErro(error))
        }
      },
    )
    return () => {
      ativo = false
    }
  }, [codigo])

  function continuar(event: FormEvent) {
    event.preventDefault()
    const normalizado = normalizarCodigo(campo)
    if (normalizado) {
      setCodigo(normalizado)
    }
  }

  async function decidir(aprovar: boolean) {
    if (emVoo.current) {
      return
    }
    emVoo.current = true
    setEnviando(true)
    setErro(null)
    try {
      await (aprovar ? aprovarAutorizacao(codigo) : negarAutorizacao(codigo))
      setResultado(aprovar ? 'autorizado' : 'negado')
      if (aprovar) {
        setVersaoLista((v) => v + 1)
      }
    } catch (error) {
      setErro(mensagemDeErro(error))
    } finally {
      emVoo.current = false
      setEnviando(false)
    }
  }

  const decidido = resultado !== null

  return (
    <main className="integracoes-page">
      <PageHeader ajudaSecao="integracoes" title="Autorizar agente MCP" description="Confira o código mostrado no terminal." />
      {!autorizacao && (!codigoDaUrl || erro) ? (
        <form className="card mcp-codigo" onSubmit={continuar}>
          <label htmlFor="mcp-codigo">Código</label>
          <input
            id="mcp-codigo"
            className="input"
            value={campo}
            onChange={(e) => setCampo(e.target.value)}
            autoComplete="off"
            placeholder="XXXX-XXXX"
          />
          <button type="submit" className="btn btn--primary">
            Continuar
          </button>
        </form>
      ) : null}
      {erro ? <InlineAlert>{erro}</InlineAlert> : null}
      {autorizacao ? (
        <section className="card integracao-card" aria-label="Pedido de autorização">
          <p>
            Agente: <strong>{autorizacao.rotulo}</strong>
          </p>
          <p>
            Código: <strong className="mcp-codigo__valor">{codigo}</strong>
          </p>
          <p>
            <time dateTime={autorizacao.criadoEm}>{`pedido às ${horaDoPedido(autorizacao.criadoEm)}`}</time>
          </p>
          <p>Só autorize se você rodou o comando agora. O código vale 10 minutos.</p>
          <div className="mcp-permissoes">
            <div>
              <h2 className="integracao-card__titulo">O agente pode</h2>
              <ul>
                <li>Ver, criar e editar tarefas</li>
                <li>Ver a capacidade semanal e ajustá-la</li>
                <li>Gerar e aprovar o plano do dia</li>
                <li>Iniciar, concluir e abortar execuções</li>
                <li>Ver o histórico</li>
                <li>Ler o seu perfil (somente leitura)</li>
                <li>Ver, criar, editar, marcar, pausar e reativar hábitos</li>
                <li>Ver, criar, editar e promover itens de decidir</li>
                <li>Ver, criar, editar, arquivar e reativar projetos</li>
                <li>Ver, criar, editar, concluir, arquivar e reabrir metas, e registrar e corrigir avanços nelas</li>
                <li>Ver, criar e editar tags</li>
              </ul>
            </div>
            <div>
              <h2 className="integracao-card__titulo">O agente não pode</h2>
              <ul>
                <li>Alterar ou apagar a conta</li>
                <li>Excluir tarefas, hábitos, itens de decidir, projetos, metas, lançamentos de avanço ou tags (mas pode tirar blocos do plano e, ao arquivar um projeto, as esperas dele são apagadas)</li>
                <li>Criar issues no GitHub (nem a automática do projeto) ou usar outras integrações</li>
                <li>Autorizar ou revogar outros agentes</li>
              </ul>
            </div>
          </div>
          {resultado === 'autorizado' ? <InlineAlert tone="success">Agente autorizado. Pode voltar ao terminal.</InlineAlert> : null}
          {resultado === 'negado' ? <InlineAlert tone="info">Autorização negada</InlineAlert> : null}
          {!decidido ? (
            <div className="integracao-card__acoes">
              <button type="button" className="btn btn--primary" disabled={enviando} onClick={() => void decidir(true)}>
                Autorizar
              </button>
              <button type="button" className="btn btn--secondary" disabled={enviando} onClick={() => void decidir(false)}>
                Negar
              </button>
            </div>
          ) : null}
        </section>
      ) : null}
      <AgentesConectados key={versaoLista} />
    </main>
  )
}
