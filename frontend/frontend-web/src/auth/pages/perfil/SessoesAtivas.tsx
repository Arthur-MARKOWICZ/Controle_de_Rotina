import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'

import { ConfirmDialog } from '../../../feedback/ConfirmDialog'
import { InlineAlert } from '../../../feedback/InlineAlert'
import { useToast } from '../../../feedback/ToastProvider'
import {
  encerrarOutrasSessoes,
  encerrarSessao,
  listarSessoes,
  type SessaoAtiva,
} from '../../api/sessaoApi'
import {
  mensagemEncerrarTodas,
  nomeDispositivo,
  textoEntrouEm,
  textoUltimaRenovacao,
} from './sessoesFormatacao'

type Props = {
  recarregarQuando?: string | null
}

/** Lista e encerra sessões web/Android. Independente do formulário de senha. */
export function SessoesAtivas({ recarregarQuando = null }: Props) {
  const toast = useToast()
  const tituloRef = useRef<HTMLHeadingElement>(null)
  const botoesRef = useRef<Record<string, HTMLButtonElement | null>>({})
  const focoPendenteRef = useRef<string | 'titulo' | 'tentar' | 'todas' | null>(null)
  const tentarDeNovoRef = useRef<HTMLButtonElement>(null)
  const botaoTodasRef = useRef<HTMLButtonElement>(null)
  const focoOrigemRetry = useRef(false)
  const [sessoes, setSessoes] = useState<SessaoAtiva[] | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [erroCarga, setErroCarga] = useState<string | null>(null)
  const [erroAcao, setErroAcao] = useState<string | null>(null)
  const [tentando, setTentando] = useState(false)
  const [alvo, setAlvo] = useState<SessaoAtiva | null>(null)
  const [todas, setTodas] = useState(false)
  const [encerrandoId, setEncerrandoId] = useState<string | null>(null)
  const [encerrandoTodas, setEncerrandoTodas] = useState(false)

  const carregar = useCallback(async (novaTentativa = false) => {
    if (novaTentativa) {
      setTentando(true)
    } else {
      setCarregando(true)
      setErroCarga(null)
    }
    try {
      setSessoes(await listarSessoes())
      setErroCarga(null)
      if (novaTentativa) {
        focoOrigemRetry.current = true
        focoPendenteRef.current = 'titulo'
      }
    } catch {
      setErroCarga('Não foi possível carregar as sessões.')
      if (novaTentativa) {
        focoOrigemRetry.current = true
        focoPendenteRef.current = 'tentar'
      }
    } finally {
      setCarregando(false)
      setTentando(false)
    }
  }, [])

  useEffect(() => {
    void carregar()
  }, [carregar, recarregarQuando])

  const outras = (sessoes ?? []).filter((s) => !s.atual)
  const ocupado = encerrandoId !== null || encerrandoTodas

  function alvoFocoAposEncerrar(id: string, ids: string[]) {
    const indice = ids.indexOf(id)
    return ids[indice + 1] ?? ids[indice - 1] ?? 'titulo'
  }

  function focoDaTentativaPodeMover() {
    const ativo = document.activeElement
    return ativo == null || ativo === document.body || ativo === tentarDeNovoRef.current
  }

  useEffect(() => {
    if (ocupado || tentando) {
      return
    }
    const alvoFoco = focoPendenteRef.current
    if (!alvoFoco) {
      return
    }
    focoPendenteRef.current = null
    const veioDoRetry = focoOrigemRetry.current
    focoOrigemRetry.current = false
    if (veioDoRetry && (alvoFoco === 'titulo' || alvoFoco === 'tentar') && !focoDaTentativaPodeMover()) {
      return
    }
    if (alvoFoco === 'titulo') {
      tituloRef.current?.focus()
      return
    }
    if (alvoFoco === 'tentar') {
      tentarDeNovoRef.current?.focus()
      return
    }
    if (alvoFoco === 'todas') {
      const todasBtn = botaoTodasRef.current
      if (todasBtn && !todasBtn.disabled) {
        todasBtn.focus()
        return
      }
      tituloRef.current?.focus()
      return
    }
    const botao = botoesRef.current[alvoFoco]
    if (botao && !botao.disabled) {
      botao.focus()
      return
    }
    tituloRef.current?.focus()
  }, [ocupado, tentando, sessoes, erroCarga])

  async function confirmarUma() {
    if (!alvo) {
      return
    }
    const sessao = alvo
    const idsAntes = outras.map((s) => s.id)
    setAlvo(null)
    setEncerrandoId(sessao.id)
    setErroAcao(null)
    try {
      const atuais = await listarSessoes()
      const aindaAtiva = atuais.some((s) => s.id === sessao.id)
      await encerrarSessao(sessao.id)
      setSessoes(await listarSessoes())
      toast.success(aindaAtiva ? 'Sessão encerrada.' : 'Essa sessão já estava encerrada.')
      focoPendenteRef.current = alvoFocoAposEncerrar(sessao.id, idsAntes)
    } catch {
      setErroAcao('Não foi possível encerrar a sessão. Tente novamente.')
      focoPendenteRef.current = sessao.id
    } finally {
      setEncerrandoId(null)
    }
  }

  async function confirmarTodas() {
    setTodas(false)
    setEncerrandoTodas(true)
    setErroAcao(null)
    try {
      await encerrarOutrasSessoes()
      setSessoes(await listarSessoes())
      toast.success('As outras sessões foram encerradas.')
      focoPendenteRef.current = 'titulo'
    } catch {
      try {
        setSessoes(await listarSessoes())
      } catch {
        /* a lista anterior permanece se a recarga também falhar */
      }
      setErroAcao('Não foi possível encerrar as outras sessões. Tente novamente.')
      focoPendenteRef.current = 'todas'
    } finally {
      setEncerrandoTodas(false)
    }
  }

  return (
    <section className="card perfil-card perfil-card--estreito sessoes-ativas" aria-labelledby="sessoes-ativas-titulo">
      <h2 id="sessoes-ativas-titulo" className="perfil-card__titulo" tabIndex={-1} ref={tituloRef}>
        Sessões ativas
      </h2>
      <p className="perfil-card__descricao">
        Veja onde sua conta está conectada e encerre sessões que você não reconhece.
      </p>

      {carregando || tentando ? (
        <p className="sessoes-ativas__carregando" role="status">
          Carregando sessões…
        </p>
      ) : null}

      {erroCarga ? (
        <>
          <InlineAlert>Não foi possível carregar as sessões.</InlineAlert>
          <button
            ref={tentarDeNovoRef}
            type="button"
            className="btn btn--secondary"
            onClick={() => {
              if (tentando) {
                return
              }
              void carregar(true)
            }}
            aria-disabled={tentando}
            aria-busy={tentando}
          >
            Tentar de novo
          </button>
        </>
      ) : null}

      {erroAcao ? <InlineAlert>{erroAcao}</InlineAlert> : null}

      {sessoes ? (
        <ul className="sessoes-ativas__lista">
          {sessoes.map((sessao) => {
            const nome = nomeDispositivo(sessao.dispositivo)
            return (
              <li
                key={sessao.id}
                className={`sessoes-ativas__item${sessao.atual ? ' sessoes-ativas__item--atual' : ''}`}
              >
                <div className="sessoes-ativas__info">
                  <p className="sessoes-ativas__nome">
                    <strong>{nome}</strong>
                    {sessao.atual ? (
                      <>
                        <span className="visually-hidden">, </span>
                        <span className="badge sessoes-ativas__selo">Este dispositivo</span>
                      </>
                    ) : null}
                  </p>
                  <p className="sessoes-ativas__meta">{sessao.atual ? 'Ativa agora' : textoUltimaRenovacao(sessao.ultimoUsoEm)}</p>
                  <p className="sessoes-ativas__meta">{textoEntrouEm(sessao.iniciadaEm)}</p>
                </div>
                {sessao.atual ? null : (
                  <button
                    type="button"
                    className="btn btn--ghost btn--danger"
                    aria-label={`Encerrar sessão em ${nome}`}
                    disabled={ocupado}
                    aria-busy={encerrandoId === sessao.id}
                    ref={(el) => {
                      botoesRef.current[sessao.id] = el
                    }}
                    onClick={() => setAlvo(sessao)}
                  >
                    {encerrandoId === sessao.id ? 'Encerrando…' : 'Encerrar'}
                  </button>
                )}
              </li>
            )
          })}
        </ul>
      ) : null}

      {sessoes && outras.length === 0 && !carregando ? (
        <p className="sessoes-ativas__vazio">Nenhuma outra sessão ativa.</p>
      ) : null}

      {outras.length > 0 ? (
        <div className="sessoes-ativas__rodape">
          <button
            ref={botaoTodasRef}
            type="button"
            className="btn btn--ghost btn--danger"
            disabled={ocupado}
            aria-busy={encerrandoTodas}
            onClick={() => setTodas(true)}
          >
            {encerrandoTodas ? 'Encerrando…' : 'Encerrar todas as outras'}
          </button>
          <p className="sessoes-ativas__nota">
            Os agentes MCP conectados não são afetados.{' '}
            <Link to="/perfil/integracoes/mcp">Gerenciar agentes MCP</Link>
          </p>
        </div>
      ) : null}

      <ConfirmDialog
        open={alvo !== null}
        title="Encerrar sessão?"
        message={`A sessão em ${nomeDispositivo(alvo?.dispositivo)} será encerrada. O acesso nesse dispositivo termina em até 15 minutos, e será preciso entrar de novo.`}
        confirmLabel="Encerrar sessão"
        cancelLabel="Cancelar"
        tomConfirmar="perigo"
        focoInicial="cancelar"
        onConfirm={() => void confirmarUma()}
        onCancel={() => setAlvo(null)}
      />
      <ConfirmDialog
        open={todas}
        title="Encerrar todas as outras sessões?"
        message={mensagemEncerrarTodas(outras.length)}
        confirmLabel="Encerrar todas as outras"
        cancelLabel="Cancelar"
        tomConfirmar="perigo"
        focoInicial="cancelar"
        conteudoExtra={
          <p className="sessoes-ativas__nota">
            <Link to="/perfil/integracoes/mcp">Gerenciar agentes MCP</Link>
          </p>
        }
        onConfirm={() => void confirmarTodas()}
        onCancel={() => setTodas(false)}
      />
    </section>
  )
}
