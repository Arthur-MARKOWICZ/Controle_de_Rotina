import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import { formatarMinutosTrabalhados } from '../historico/formatacao'
import {
  buscarColunasNotion,
  importarNotion,
  listarBasesNotion,
  preverImportacaoNotion,
  type BaseNotion,
  type ColunasNotion,
  type PedidoImportacaoNotion,
  type PreviaNotion,
  type ResultadoImportacaoNotion,
} from './integracaoNotionApi'

type Aviso = PreviaNotion['novas'][number]['avisos'][number]
type Motivo = PreviaNotion['ignoradas'][number]['motivo']

const AVISOS: Record<Aviso, (minutos: number) => string> = {
  SEM_ESTIMATIVA: () => 'Sem estimativa: usamos 30 min',
  ESTIMATIVA_INVALIDA: () => 'Estimativa inválida: usamos 30 min',
  ESTIMATIVA_ARREDONDADA: (minutos) => `Estimativa arredondada para ${formatarMinutosTrabalhados(minutos)}`,
  PRAZO_PASSADO: () => 'O prazo já passou: entra sem prazo',
  TITULO_CORTADO: () => 'Título cortado em 120 caracteres',
}

const MOTIVOS: Record<Motivo, string> = {
  SEM_TITULO: 'sem título',
  CONCLUIDA: 'concluída',
  JA_IMPORTADA: 'já importada',
}

const data = (iso: string) => new Date(iso).toLocaleDateString('pt-BR', { timeZone: 'America/Sao_Paulo' })

const plural = (n: number, um: string, varios: string) => `${n} ${n === 1 ? um : varios}`

function resumo(previa: PreviaNotion): string {
  const comAviso = previa.novas.filter((l) => l.avisos.length > 0).length
  const de = (motivo: Motivo) => previa.ignoradas.filter((l) => l.motivo === motivo).length
  return [
    comAviso ? `${comAviso} com aviso` : '',
    de('JA_IMPORTADA') ? plural(de('JA_IMPORTADA'), 'já importada', 'já importadas') : '',
    de('CONCLUIDA') ? plural(de('CONCLUIDA'), 'concluída', 'concluídas') : '',
    de('SEM_TITULO') ? `${de('SEM_TITULO')} sem título` : '',
  ]
    .filter(Boolean)
    .map((parte) => ` · ${parte}`)
    .join('')
}

/** Parte conectada do card: base, colunas, prévia e botão de importar. */
export function NotionImportacao({ aoFalhar }: { aoFalhar: (error: unknown) => void }) {
  const [versao, setVersao] = useState(0)
  const [bases, setBases] = useState<BaseNotion[] | null>(null)
  const [baseId, setBaseId] = useState('')
  const [colunas, setColunas] = useState<ColunasNotion | null>(null)
  const [pedido, setPedido] = useState<PedidoImportacaoNotion | null>(null)
  const [previa, setPrevia] = useState<PreviaNotion | null>(null)
  const [erro, setErro] = useState<string | null>(null)
  const [resultado, setResultado] = useState<ResultadoImportacaoNotion | null>(null)
  const [importando, setImportando] = useState(false)
  /** Muda depois de importar, para a prévia mostrar o que já entrou. */
  const [rodada, setRodada] = useState(0)

  function falhar(error: unknown) {
    setErro(error instanceof Error ? error.message : 'Não foi possível falar com o servidor.')
    aoFalhar(error)
  }

  // Cada efeito ignora a resposta de uma escolha que já mudou.
  useEffect(() => {
    let atual = true
    listarBasesNotion().then(
      (lista) => {
        if (!atual) return
        setBases(lista)
        setBaseId((escolhida) => (lista.some((b) => b.id === escolhida) ? escolhida : (lista[0]?.id ?? '')))
      },
      (error) => atual && falhar(error),
    )
    return () => {
      atual = false
    }
  }, [versao])

  // Espera a lista: ao tentar de novo, a base escolhida pode ter sumido.
  useEffect(() => {
    if (!baseId || !bases) return
    let atual = true
    buscarColunasNotion(baseId).then(
      (lidas) => {
        if (!atual) return
        setColunas(lidas)
        setPedido((anterior) => {
          // Ao tentar de novo na mesma base, mantém o que foi escolhido e ainda existe.
          const mesma = anterior?.baseId === baseId ? anterior : null
          const coluna = (campo: 'prazo' | 'estimativa' | 'conclusao') => {
            const escolhida = mesma?.[campo]
            return escolhida === null || lidas[campo].some((c) => c.id === escolhida)
              ? (escolhida ?? null)
              : (lidas[campo][0]?.id ?? null)
          }
          return {
            baseId,
            prazo: coluna('prazo'),
            estimativa: coluna('estimativa'),
            unidade: mesma?.unidade ?? 'MINUTOS',
            conclusao: coluna('conclusao'),
          }
        })
      },
      (error) => atual && falhar(error),
    )
    return () => {
      atual = false
    }
  }, [baseId, bases])

  useEffect(() => {
    if (!pedido) return
    let atual = true
    let espera: ReturnType<typeof setTimeout> | undefined
    setPrevia(null)
    const prever = (tentativa: number) =>
      preverImportacaoNotion(pedido).then(
        (lida) => atual && setPrevia(lida),
        (error) => {
          if (!atual) return
          // A prévia da escolha anterior ainda corre no servidor: espera ela acabar.
          if (error instanceof ApiError && error.title === 'Importação do Notion em andamento' && tentativa < 60) {
            espera = setTimeout(() => void prever(tentativa + 1), 1000)
          } else {
            falhar(error)
          }
        },
      )
    void prever(0)
    return () => {
      atual = false
      clearTimeout(espera)
    }
  }, [pedido, rodada])

  function limpar() {
    setErro(null)
    setResultado(null)
    setPrevia(null)
  }

  function escolherBase(id: string) {
    limpar()
    setColunas(null)
    setPedido(null)
    setBaseId(id)
  }

  function escolher(mudanca: Partial<PedidoImportacaoNotion>) {
    if (!pedido) return
    limpar()
    setPedido({ ...pedido, ...mudanca })
  }

  /** Relê bases e colunas; base e colunas escolhidas continuam, se ainda existirem. */
  function tentarDeNovo() {
    limpar()
    setBases(null)
    setVersao((v) => v + 1)
  }

  async function importar() {
    if (!pedido) return
    setImportando(true)
    setErro(null)
    setResultado(null)
    try {
      setResultado(await importarNotion(pedido))
      setRodada((r) => r + 1)
    } catch (error) {
      falhar(error)
    } finally {
      setImportando(false)
    }
  }

  const seletor = (
    campo: 'prazo' | 'estimativa' | 'conclusao',
    rotulo: string,
    opcoes: ColunasNotion['prazo'],
  ) => (
    <div className="field">
      <label htmlFor={`notion-${campo}`}>{rotulo}</label>
      <select
        id={`notion-${campo}`}
        value={pedido?.[campo] ?? ''}
        onChange={(event) => escolher({ [campo]: event.target.value || null })}
        disabled={importando}
      >
        <option value="">Não importar</option>
        {opcoes.map((opcao) => (
          <option key={opcao.id} value={opcao.id}>
            {opcao.nome}
          </option>
        ))}
      </select>
    </div>
  )

  const falha = erro ? (
    <div className="integracao-card__acoes">
      <InlineAlert>{erro}</InlineAlert>
      <button type="button" className="btn btn--secondary" onClick={tentarDeNovo}>
        Tentar de novo
      </button>
    </div>
  ) : null

  if (!bases) {
    return falha ?? <p className="integracao-card__status">Carregando bases…</p>
  }
  if (bases.length === 0) {
    return (
      <div className="integracao-card__acoes">
        <p className="integracao-card__status">
          Nenhuma base acessível. No Notion, abra a base, escolha ••• → Connections e compartilhe com a sua
          integração.
        </p>
        <button type="button" className="btn btn--secondary" onClick={tentarDeNovo}>
          Atualizar
        </button>
      </div>
    )
  }

  const novas = previa?.novas.length ?? 0

  return (
    <>
      <div className="field">
        <label htmlFor="notion-base">Base</label>
        <select
          id="notion-base"
          value={baseId}
          onChange={(event) => escolherBase(event.target.value)}
          disabled={importando}
        >
          {bases.map((base) => (
            <option key={base.id} value={base.id}>
              {base.nome || '(base sem nome)'}
            </option>
          ))}
        </select>
      </div>

      {colunas && pedido?.baseId === baseId ? (
        <div className="integracao-notion__colunas">
          <div className="field">
            <label htmlFor="notion-titulo-coluna">Título</label>
            <select id="notion-titulo-coluna" value={colunas.titulo.id} disabled>
              <option value={colunas.titulo.id}>{colunas.titulo.nome}</option>
            </select>
          </div>
          {seletor('prazo', 'Prazo', colunas.prazo)}
          {seletor('estimativa', 'Estimativa', colunas.estimativa)}
          <div className="field">
            <label htmlFor="notion-unidade">Unidade da estimativa</label>
            <select
              id="notion-unidade"
              value={pedido.unidade}
              onChange={(event) => escolher({ unidade: event.target.value as PedidoImportacaoNotion['unidade'] })}
              disabled={importando}
            >
              <option value="MINUTOS">minutos</option>
              <option value="HORAS">horas</option>
            </select>
          </div>
          {seletor('conclusao', 'Conclusão', colunas.conclusao)}
        </div>
      ) : null}

      {previa ? (
        <>
          <p className="integracao-card__status">
            <strong>{plural(novas, 'nova', 'novas')}</strong>
            {resumo(previa)}
          </p>
          {previa.restantes > 0 ? (
            <InlineAlert tone="info">{`São 500 por vez: restam ${previa.restantes} para uma próxima importação.`}</InlineAlert>
          ) : null}
          {previa.leituraParcial ? (
            <InlineAlert tone="info">A base é grande demais: a leitura foi parcial.</InlineAlert>
          ) : null}
          <div className="integracao-notion__rolagem" role="region" aria-label="Prévia da importação" tabIndex={0}>
            <table className="integracao-notion__tabela">
              <thead>
                <tr>
                  <th scope="col">Tarefa</th>
                  <th scope="col">Prazo</th>
                  <th scope="col">Duração</th>
                </tr>
              </thead>
              <tbody>
                {previa.novas.map((linha, i) => (
                  <tr key={`nova-${i}`}>
                    <td>
                      {linha.titulo}
                      {linha.avisos.map((aviso) => (
                        <span key={aviso} className="integracao-notion__aviso">
                          {AVISOS[aviso](linha.duracaoMinutos)}
                        </span>
                      ))}
                    </td>
                    <td>{linha.prazo ? data(linha.prazo) : '—'}</td>
                    <td>{formatarMinutosTrabalhados(linha.duracaoMinutos)}</td>
                  </tr>
                ))}
                {previa.ignoradas.map((linha, i) => (
                  <tr key={`fora-${i}`} className="integracao-notion__fora">
                    <td>
                      {linha.titulo || '(sem título)'}
                      <span className="integracao-notion__aviso">{`Fica de fora: ${MOTIVOS[linha.motivo]}`}</span>
                    </td>
                    <td>—</td>
                    <td>—</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      ) : erro ? null : (
        <p className="integracao-card__status">Montando a prévia…</p>
      )}

      {falha}
      {resultado ? (
        <>
          <InlineAlert tone="success">
            {`${plural(resultado.criadas, 'tarefa criada', 'tarefas criadas')}, ${plural(resultado.ignoradas, 'ignorada', 'ignoradas')}.`}
          </InlineAlert>
          <Link to="/tarefas">Ver em Tarefas</Link>
        </>
      ) : null}

      {previa ? (
        <div className="integracao-card__acoes">
          <button
            type="button"
            className="btn btn--primary"
            onClick={() => void importar()}
            disabled={importando || novas === 0}
            aria-busy={importando}
          >
            {importando ? 'Importando…' : `Importar ${plural(novas, 'tarefa', 'tarefas')}`}
          </button>
        </div>
      ) : null}
    </>
  )
}
