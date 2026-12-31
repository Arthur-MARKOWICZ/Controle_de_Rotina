import { useEffect, useReducer, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'

import { ApiError } from '../../auth/api/authApi'
import { InlineAlert } from '../../feedback/InlineAlert'
import { useToast } from '../../feedback/ToastProvider'
import { PageHeader } from '../../layout/PageHeader'
import { useAlteracoesNaoSalvas } from '../../layout/useAlteracoesNaoSalvas'
import { dataHojeIso } from '../../planner/data'
import { buscarObjetivo, criarObjetivosLote } from '../api/objetivoApi'
import { gerarId } from '../gerarId'
import { lerErroDoLote, type ErroDoLote } from '../planejamento/erroDoLote'
import { PassoHabitos } from '../planejamento/PassoHabitos'
import { PassoMetas } from '../planejamento/PassoMetas'
import { PassoPeriodo } from '../planejamento/PassoPeriodo'
import {
  anosDisponiveis,
  divergeDoGravado,
  estadoInicial,
  metasPreenchidas,
  montarLote,
  planejamentoReducer,
  validarPlanejamento,
  type AcaoPlanejamento,
  type Passo,
} from '../planejamento/planejamento'
import { useHabitosAtivos } from '../planejamento/useHabitosAtivos'

const PASSOS: Record<Passo, string> = { 1: 'Metas', 2: 'Período', 3: 'Hábitos' }

const JA_GRAVADAS =
  'As metas já haviam sido gravadas com os dados anteriores. O que você mudou depois não foi salvo: confira a lista e ajuste por lá.'
const LOTE_EM_CONFLITO =
  'Parte destas metas já havia sido gravada numa tentativa anterior, e nada novo foi criado agora. Confira a lista e crie o que faltar por lá.'

/** O lote é tudo ou nada: basta a primeira meta existir para ele ter sido gravado. */
async function foiGravada(id: string): Promise<boolean> {
  try {
    await buscarObjetivo(id)
    return true
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      return false
    }
    // Sem resposta clara não se reenvia: a mensagem é a genérica de falha na criação.
    throw new Error('Não foi possível conferir o envio anterior.', { cause: error })
  }
}

export function PlanejarAnoPage() {
  const hojeIso = dataHojeIso()
  const navigate = useNavigate()
  const toast = useToast()
  const [estado, dispatch] = useReducer(planejamentoReducer, null, () => estadoInicial(hojeIso, gerarId()))
  const [passo, setPasso] = useState<Passo>(1)
  /** Até que passo já houve tentativa: os erros dele ficam visíveis e somem ao corrigir. */
  const [validado, setValidado] = useState<Passo | null>(null)
  const [erroApi, setErroApi] = useState<ErroDoLote | null>(null)
  const [enviando, setEnviando] = useState(false)
  const [criadas, setCriadas] = useState<number | null>(null)
  /** O lote gravado não pode mais ser reenviado: só resta orientar. */
  const [jaGravadas, setJaGravadas] = useState<string | null>(null)
  const enviandoRef = useRef(false)
  /** Último envio sem resposta: não se sabe se foi gravado. */
  const semRespostaRef = useRef<{ id: string; corpo: string } | null>(null)
  const tituloRef = useRef<HTMLHeadingElement>(null)
  const passoAnteriorRef = useRef<Passo>(1)

  const metas = metasPreenchidas(estado)
  const { dialog } = useAlteracoesNaoSalvas(criadas == null && metas.length > 0)
  const habitos = useHabitosAtivos(passo === 3)
  const erros = validado ? validarPlanejamento(estado, hojeIso, validado) : null

  useEffect(() => {
    if (passoAnteriorRef.current !== passo) {
      passoAnteriorRef.current = passo
      tituloRef.current?.focus()
    }
  }, [passo])

  // Navega num efeito: a guarda de saída já precisa ter visto que não há mais o que perder.
  useEffect(() => {
    if (criadas != null) {
      toast.success(criadas === 1 ? '1 meta criada' : `${criadas} metas criadas`)
      navigate(`/metas?ano=${estado.ano}`)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [criadas])

  function alterar(acao: AcaoPlanejamento) {
    setErroApi(null)
    dispatch(acao)
  }

  /** Mostra os erros até `ate` e, se houver, abre o primeiro passo com problema. */
  function validar(ate: Passo): boolean {
    setValidado(ate)
    const resultado = validarPlanejamento(estado, hojeIso, ate)
    if (resultado.passo != null) {
      setPasso(resultado.passo)
    }
    return resultado.passo == null
  }

  function avancar() {
    if (validar(passo)) {
      setPasso((passo + 1) as Passo)
    }
  }

  async function criar() {
    if (enviandoRef.current || jaGravadas || !validar(3)) {
      return
    }
    enviandoRef.current = true
    setEnviando(true)
    setErroApi(null)
    const lote = montarLote(estado)
    const corpo = JSON.stringify(lote)
    const liberar = () => {
      enviandoRef.current = false
      setEnviando(false)
    }
    const orientar = (mensagem: string) => {
      setJaGravadas(mensagem)
      liberar()
    }
    let enviou = false
    try {
      // Reenviar outros dados com os mesmos ids devolveria o gravado antes: confere primeiro.
      const semResposta = semRespostaRef.current
      if (semResposta && semResposta.corpo !== corpo && (await foiGravada(semResposta.id))) {
        orientar(JA_GRAVADAS)
        return
      }
      enviou = true
      const gravadas = await criarObjetivosLote(lote)
      if (divergeDoGravado(lote.metas, gravadas)) {
        orientar(JA_GRAVADAS)
        return
      }
      setCriadas(lote.metas.length)
    } catch (error) {
      if (error instanceof ApiError && error.title === 'Lote em conflito') {
        orientar(LOTE_EM_CONFLITO)
        return
      }
      // Só um 4xx garante que nada foi gravado.
      if (enviou && !(error instanceof ApiError && error.status >= 400 && error.status < 500)) {
        semRespostaRef.current = { id: lote.metas[0].id, corpo }
      }
      const erro = lerErroDoLote(error, lote.metas.map((meta) => meta.id))
      setErroApi(erro)
      if (erro.passo) {
        setPasso(erro.passo)
      }
      liberar()
    }
  }

  const rotuloCriar =
    metas.length === 0 ? 'Criar metas' : metas.length === 1 ? 'Criar 1 meta' : `Criar ${metas.length} metas`
  const comum = { erros: erros?.metas ?? {}, erroApi, dispatch: alterar }

  return (
    <main className="objetivos-page planejar-page">
      {dialog}
      <PageHeader
        ajudaSecao="objetivos"
        title="Planejar o ano"
        description="Três passos curtos. Dá para criar as metas a partir de qualquer um."
        actions={
          <Link to="/metas" className="btn btn--secondary">
            Voltar a Metas
          </Link>
        }
      />

      <div className="field planejar-ano">
        <label htmlFor="planejar-ano">Ano</label>
        <select
          id="planejar-ano"
          value={estado.ano}
          disabled={enviando}
          onChange={(e) => alterar({ tipo: 'ano', ano: Number(e.target.value) })}
        >
          {anosDisponiveis(hojeIso).map((ano) => (
            <option key={ano} value={ano}>
              {ano}
            </option>
          ))}
        </select>
      </div>

      <ol className="planejar-passos" aria-label="Passos">
        {([1, 2, 3] as const).map((n) => (
          <li key={n} aria-current={n === passo ? 'step' : undefined}>
            {n}. {PASSOS[n]}
          </li>
        ))}
      </ol>

      <h2 ref={tituloRef} tabIndex={-1} className="planejar-titulo">
        {PASSOS[passo]}
      </h2>

      <fieldset className="planejar-conteudo" disabled={enviando}>
        {passo === 1 ? (
          <>
            <p className="plano-dia-meta">
              Sem ajuste, cada meta vale de janeiro a dezembro de {estado.ano}, sem hábito.
            </p>
            <PassoMetas metas={estado.metas} {...comum} />
          </>
        ) : passo === 2 ? (
          <PassoPeriodo metas={metas} ano={estado.ano} hojeIso={hojeIso} {...comum} />
        ) : (
          <PassoHabitos metas={metas} habitos={habitos} {...comum} />
        )}
      </fieldset>

      {erros?.geral ? <InlineAlert>{erros.geral}</InlineAlert> : null}
      {erroApi && !erroApi.metaId ? <InlineAlert>{erroApi.mensagem}</InlineAlert> : null}
      {jaGravadas ? (
        <>
          <InlineAlert>{jaGravadas}</InlineAlert>
          <Link to="/metas" className="btn btn--secondary">
            Ver metas
          </Link>
        </>
      ) : null}

      <div className="planejar-acoes">
        {passo > 1 ? (
          <button type="button" className="btn btn--secondary" onClick={() => setPasso((passo - 1) as Passo)}>
            Voltar
          </button>
        ) : null}
        {passo < 3 ? (
          <button type="button" className="btn btn--secondary" onClick={avancar}>
            Avançar
          </button>
        ) : null}
        <button
          type="button"
          className="btn btn--primary"
          disabled={enviando || jaGravadas != null}
          aria-busy={enviando}
          onClick={() => void criar()}
        >
          {enviando ? 'Criando…' : rotuloCriar}
        </button>
      </div>
    </main>
  )
}
