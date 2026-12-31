import { useEffect, useRef, useState, type FormEvent } from 'react'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import { useConfirmDialog } from '../feedback/useConfirmDialog'
import { useToast } from '../feedback/ToastProvider'
import {
  corrigirLancamento,
  criarLancamento,
  listarLancamentos,
  removerLancamento,
  type Lancamento,
  type ObjetivoResponse,
  type PageLancamento,
} from './api/objetivoApi'
import { gerarId } from './gerarId'
import { formatarData, naoIniciada } from './prazoObjetivo'
import { ALVO_VALOR_MAX, lerQuantidade } from './validation/objetivoForm'

type Props = {
  objetivo: ObjetivoResponse
  hojeIso: string
  /** Um lançamento mudou (ou a meta mudou em outro lugar): relê a meta. */
  aoMudar: () => void
}

type Erros = { valor?: string; data?: string }

const ERRO_VALOR = `Informe um número inteiro de 1 a ${ALVO_VALOR_MAX.toLocaleString('pt-BR')}.`

function mensagem(error: unknown, fallback: string): string {
  return error instanceof ApiError ? error.message : fallback
}

function validar(valor: string, data: string, objetivo: ObjetivoResponse, hojeIso: string): Erros {
  const erros: Erros = {}
  if (lerQuantidade(valor) == null) {
    erros.valor = ERRO_VALOR
  }
  if (!data) {
    erros.data = 'Informe a data.'
  } else if (data > hojeIso) {
    erros.data = 'A data não pode ser no futuro.'
  } else if (objetivo.inicio && data < objetivo.inicio) {
    erros.data = 'A data não pode ser antes do início da meta.'
  } else if (objetivo.prazo && data > objetivo.prazo) {
    erros.data = 'A data não pode ser depois do prazo.'
  }
  return erros
}

/** Lançamentos de avanço de uma meta com alvo à mão: lançar, corrigir e remover em meta ativa. */
export function ObjetivoLancamentos({ objetivo, hojeIso, aoMudar }: Props) {
  const toast = useToast()
  const { confirm, dialog } = useConfirmDialog()
  const unidade = objetivo.alvo?.unidade ?? ''
  const ativa = objetivo.status === 'ATIVO'
  const podeLancar = ativa && !naoIniciada(objetivo.inicio, hojeIso)
  const ultimaData = objetivo.prazo && objetivo.prazo < hojeIso ? objetivo.prazo : hojeIso

  const [lista, setLista] = useState<PageLancamento | null>(null)
  const [erroLista, setErroLista] = useState<string | null>(null)
  const [pagina, setPagina] = useState(0)
  const [versao, setVersao] = useState(0)

  const [valor, setValor] = useState('')
  // Sem escolha da pessoa, a data acompanha a virada do dia e a mudança do prazo.
  const [dataEscolhida, setDataEscolhida] = useState<string | null>(null)
  const data = dataEscolhida ?? ultimaData
  const [erros, setErros] = useState<Erros>({})
  const [erro, setErro] = useState<string | null>(null)
  const [enviando, setEnviando] = useState(false)
  const [edicao, setEdicao] = useState<{
    id: string
    valor: string
    data: string
    dataGravada: string
  } | null>(null)
  // O id só troca depois do sucesso: tentar de novo reenvia o mesmo lançamento.
  const idRef = useRef(gerarId())
  const ocupadoRef = useRef(false)

  useEffect(() => {
    let vivo = true
    async function carregar() {
      try {
        const resposta = await listarLancamentos(objetivo.id, pagina)
        if (!vivo) {
          return
        }
        if (resposta.content.length === 0 && pagina > 0) {
          setPagina(pagina - 1)
          return
        }
        setLista(resposta)
        setErroLista(null)
      } catch (error) {
        if (vivo) {
          setErroLista(mensagem(error, 'Não foi possível carregar os lançamentos.'))
        }
      }
    }
    void carregar()
    return () => {
      vivo = false
    }
  }, [objetivo.id, objetivo.updatedAt, pagina, versao])

  function mudou() {
    setVersao((n) => n + 1)
    aoMudar()
  }

  /** Executa uma escrita por vez; 409 significa que a meta mudou e precisa ser relida. */
  async function escrever(acao: () => Promise<void>, fallback: string) {
    if (ocupadoRef.current) {
      return
    }
    ocupadoRef.current = true
    setEnviando(true)
    setErro(null)
    try {
      await acao()
    } catch (error) {
      setErro(mensagem(error, fallback))
      if (error instanceof ApiError && error.status === 409) {
        aoMudar()
      }
    } finally {
      ocupadoRef.current = false
      setEnviando(false)
    }
  }

  async function lancar(event: FormEvent) {
    event.preventDefault()
    const validacao = validar(valor, data, objetivo, hojeIso)
    setErros(validacao)
    const quantidade = lerQuantidade(valor)
    if (quantidade == null || validacao.data) {
      return
    }
    await escrever(async () => {
      const enviado = { id: idRef.current, data, valor: quantidade }
      const salvo = await criarLancamento(objetivo.id, enviado)
      idRef.current = gerarId()
      setValor('')
      if (salvo.valor !== enviado.valor || salvo.data !== enviado.data) {
        setErro(
          `Esse lançamento já tinha sido gravado (${salvo.valor} ${unidade} em ${formatarData(salvo.data, hojeIso)}). Confira a lista.`,
        )
      } else {
        toast.success('Avanço lançado')
      }
      mudou()
    }, 'Não foi possível lançar o avanço.')
  }

  async function salvarCorrecao(event: FormEvent) {
    event.preventDefault()
    if (!edicao) {
      return
    }
    const validacao = validar(edicao.valor, edicao.data, objetivo, hojeIso)
    const quantidade = lerQuantidade(edicao.valor)
    // A data só é conferida e enviada se mudou: um lançamento fora do período aceita corrigir a quantidade.
    const novaData = edicao.data === edicao.dataGravada ? undefined : edicao.data
    const erroData = novaData === undefined ? undefined : validacao.data
    if (quantidade == null || erroData) {
      setErro(validacao.valor ?? erroData ?? null)
      return
    }
    await escrever(async () => {
      await corrigirLancamento(objetivo.id, edicao.id, { data: novaData, valor: quantidade })
      setEdicao(null)
      toast.success('Lançamento corrigido')
      mudou()
    }, 'Não foi possível corrigir o lançamento.')
  }

  async function remover(lancamento: Lancamento) {
    const confirmado = await confirm({
      title: 'Remover lançamento?',
      message: `${lancamento.valor} ${unidade} em ${formatarData(lancamento.data, hojeIso)} deixam de contar no avanço.`,
      confirmLabel: 'Remover',
      tomConfirmar: 'perigo',
    })
    if (!confirmado) {
      return
    }
    await escrever(async () => {
      await removerLancamento(objetivo.id, lancamento.id)
      toast.success('Lançamento removido')
      mudou()
    }, 'Não foi possível remover o lançamento.')
  }

  const totalPaginas = lista?.page.totalPages ?? 0

  return (
    <section className="objetivo-lancamentos" aria-labelledby="objetivo-lancamentos-titulo">
      {dialog}
      <h2 id="objetivo-lancamentos-titulo">Lançamentos</h2>

      {podeLancar ? (
        <form className="objetivo-lancamentos__form" onSubmit={(e) => void lancar(e)} noValidate>
          <div className="field">
            <label htmlFor="lancamento-valor">Quantidade ({unidade})</label>
            <input
              id="lancamento-valor"
              type="text"
              inputMode="numeric"
              value={valor}
              aria-invalid={erros.valor ? true : undefined}
              aria-describedby={erros.valor ? 'lancamento-valor-erro' : undefined}
              onChange={(e) => setValor(e.target.value)}
            />
            {erros.valor ? (
              <p id="lancamento-valor-erro" className="field-error">
                {erros.valor}
              </p>
            ) : null}
          </div>
          <div className="field">
            <label htmlFor="lancamento-data">Data</label>
            <input
              id="lancamento-data"
              type="date"
              min={objetivo.inicio ?? undefined}
              max={ultimaData}
              value={data}
              aria-invalid={erros.data ? true : undefined}
              aria-describedby={erros.data ? 'lancamento-data-erro' : undefined}
              onChange={(e) => setDataEscolhida(e.target.value)}
            />
            {erros.data ? (
              <p id="lancamento-data-erro" className="field-error">
                {erros.data}
              </p>
            ) : null}
          </div>
          <button type="submit" className="btn btn--primary" disabled={enviando} aria-busy={enviando}>
            Lançar
          </button>
        </form>
      ) : null}

      {erro ? <InlineAlert>{erro}</InlineAlert> : null}
      {erroLista ? (
        <>
          <InlineAlert>{erroLista}</InlineAlert>
          <button type="button" className="btn btn--secondary" onClick={() => setVersao((n) => n + 1)}>
            Tentar de novo
          </button>
        </>
      ) : null}

      {!erroLista && lista?.content.length === 0 ? (
        <p className="objetivo-lancamentos__vazio">Nenhum avanço lançado ainda.</p>
      ) : null}

      {lista && lista.content.length > 0 ? (
        <ul className="objetivo-lancamentos__lista">
          {lista.content.map((lancamento) => {
            const quando = formatarData(lancamento.data, hojeIso)
            return (
              <li key={lancamento.id} className="objetivo-lancamentos__item">
                {ativa && edicao?.id === lancamento.id ? (
                  <form
                    className="objetivo-lancamentos__form"
                    onSubmit={(e) => void salvarCorrecao(e)}
                    noValidate
                  >
                    <div className="field">
                      <label htmlFor="correcao-valor">Nova quantidade</label>
                      <input
                        id="correcao-valor"
                        type="text"
                        inputMode="numeric"
                        value={edicao.valor}
                        onChange={(e) => setEdicao({ ...edicao, valor: e.target.value })}
                      />
                    </div>
                    <div className="field">
                      <label htmlFor="correcao-data">Nova data</label>
                      <input
                        id="correcao-data"
                        type="date"
                        min={objetivo.inicio ?? undefined}
                        max={ultimaData}
                        value={edicao.data}
                        onChange={(e) => setEdicao({ ...edicao, data: e.target.value })}
                      />
                    </div>
                    <button type="submit" className="btn btn--primary btn--sm" disabled={enviando}>
                      Salvar
                    </button>
                    <button
                      type="button"
                      className="btn btn--ghost btn--sm"
                      onClick={() => {
                        setEdicao(null)
                        setErro(null)
                      }}
                    >
                      Cancelar
                    </button>
                  </form>
                ) : (
                  <>
                    <span className="objetivo-lancamentos__data">{quando}</span>
                    <strong>
                      {lancamento.valor.toLocaleString('pt-BR')} {unidade}
                    </strong>
                    {lancamento.foraDoPeriodo ? (
                      <span className="objetivo-lancamentos__aviso">Fora do período da meta</span>
                    ) : null}
                    {ativa ? (
                      <span className="objetivo-lancamentos__acoes">
                        <button
                          type="button"
                          className="btn btn--ghost btn--sm"
                          aria-label={`Corrigir lançamento de ${quando}`}
                          disabled={enviando}
                          onClick={() => {
                            setErro(null)
                            setEdicao({
                              id: lancamento.id,
                              valor: String(lancamento.valor),
                              data: lancamento.data,
                              dataGravada: lancamento.data,
                            })
                          }}
                        >
                          Corrigir
                        </button>
                        <button
                          type="button"
                          className="btn btn--ghost btn--sm"
                          aria-label={`Remover lançamento de ${quando}`}
                          disabled={enviando}
                          onClick={() => void remover(lancamento)}
                        >
                          Remover
                        </button>
                      </span>
                    ) : null}
                  </>
                )}
              </li>
            )
          })}
        </ul>
      ) : null}

      {totalPaginas > 1 ? (
        <div className="objetivos-paginacao">
          <button
            type="button"
            className="btn btn--secondary"
            disabled={pagina <= 0}
            onClick={() => setPagina(pagina - 1)}
          >
            Anterior
          </button>
          <span>
            Página {pagina + 1} de {totalPaginas}
          </span>
          <button
            type="button"
            className="btn btn--secondary"
            disabled={pagina >= totalPaginas - 1}
            onClick={() => setPagina(pagina + 1)}
          >
            Próxima
          </button>
        </div>
      ) : null}
    </section>
  )
}
