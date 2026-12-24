import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'

import { ApiError } from '../../auth/api/authApi'
import {
  adicionarDiasIso,
  formatarDataIso,
  formatarIntervaloSemana,
  inicioSemana,
} from '../../capacidade/semana'
import { InlineAlert } from '../../feedback/InlineAlert'
import { Skeleton } from '../../feedback/Skeleton'
import { PageHeader } from '../../layout/PageHeader'
import { PeriodoNav } from '../../layout/PeriodoNav'
import { listarExecucoes, type ItemExecucaoResponse } from '../../execucao/api/execucaoApi'
import {
  consultarHistoricoDia,
  consultarHistoricoSemana,
  consultarSemanaPorDia,
  type HistoricoResumoResponse,
} from '../api/historicoApi'
import {
  formatarDataCurtaPtBr,
  formatarMinutosTrabalhados,
  tituloDiaHistorico,
  tituloSemanaHistorico,
} from '../formatacao'
import { CartaoCalibracao } from '../CartaoCalibracao'
import { GraficoXpSemana, type PontoXpDia } from '../GraficoXpSemana'
import { ListaBlocosDia, TabelaSemana } from '../TabelaHistorico'
import { Variacao } from '../Variacao'

type VisaoHistorico = 'dia' | 'semana'

const VISOES: { valor: VisaoHistorico; label: string }[] = [
  { valor: 'dia', label: 'Dia' },
  { valor: 'semana', label: 'Semana' },
]

const REFERENCIA_COMPARACAO: Record<VisaoHistorico, string> = {
  dia: 'ao dia anterior',
  semana: 'à semana passada',
}

type FormatoHistorico = 'resumo' | 'tabela'

const FORMATOS: { valor: FormatoHistorico; label: string }[] = [
  { valor: 'resumo', label: 'Resumo' },
  { valor: 'tabela', label: 'Tabela' },
]

const CHAVE_FORMATO = 'historico.formato'

function lerFormato(): FormatoHistorico {
  try {
    return window.localStorage.getItem(CHAVE_FORMATO) === 'tabela' ? 'tabela' : 'resumo'
  } catch {
    return 'resumo'
  }
}

function guardarFormato(formato: FormatoHistorico) {
  try {
    window.localStorage.setItem(CHAVE_FORMATO, formato)
  } catch {
    /* sem armazenamento (modo privado): a escolha vale só nesta visita */
  }
}

type Resumos = {
  /** Período (visão + data) a que estes números pertencem. */
  chave: string
  atual: HistoricoResumoResponse
  anterior: HistoricoResumoResponse
  dias: HistoricoResumoResponse[] | null
  pontosXp: PontoXpDia[] | null
}

type Blocos =
  | { tipo: 'carregando' }
  | { tipo: 'erro'; mensagem: string }
  | { tipo: 'pronto'; itens: ItemExecucaoResponse[] }

function mensagemErro(error: unknown, fallback: string): string {
  if (error instanceof ApiError || error instanceof Error) {
    return error.message
  }
  return fallback
}

function resumoVazio(resumo: HistoricoResumoResponse): boolean {
  return (
    resumo.tarefasFinalizadas === 0 &&
    resumo.blocosConcluidos === 0 &&
    resumo.minutosTrabalhados === 0 &&
    resumo.xpGanho === 0
  )
}

async function carregarDia(dataDia: string): Promise<Resumos> {
  const chave = `dia:${dataDia}`
  const [atual, anterior] = await Promise.all([
    consultarHistoricoDia(dataDia),
    consultarHistoricoDia(adicionarDiasIso(dataDia, -1)),
  ])
  return { chave, atual, anterior, dias: null, pontosXp: null }
}

async function carregarSemana(semanaInicio: string): Promise<Resumos> {
  const chave = `semana:${semanaInicio}`
  const [atual, anterior, dias] = await Promise.all([
    consultarHistoricoSemana(semanaInicio),
    consultarHistoricoSemana(adicionarDiasIso(semanaInicio, -7)),
    consultarSemanaPorDia(semanaInicio),
  ])
  const pontosXp = dias.map((dia) => ({ data: dia.periodo.inicio, xp: dia.xpGanho }))
  return { chave, atual, anterior, dias, pontosXp }
}

function Metrica({
  rotulo,
  valor,
  atual,
  anterior,
}: {
  rotulo: string
  valor: string | number
  atual: number
  anterior: number
}) {
  return (
    <div className="historico-metrica">
      <dt>{rotulo}</dt>
      <dd>
        <span className="historico-metrica__valor">{valor}</span>
        <Variacao atual={atual} anterior={anterior} />
      </dd>
    </div>
  )
}

function ResumoCard({
  titulo,
  subtitulo,
  resumo,
  anterior,
  referencia,
}: {
  titulo: string
  subtitulo: string
  resumo: HistoricoResumoResponse
  anterior: HistoricoResumoResponse
  referencia: string
}) {
  return (
    <section className="historico-card card" aria-labelledby="historico-resumo-titulo">
      <header>
        <h2 id="historico-resumo-titulo">{titulo}</h2>
        <p className="historico-periodo">{subtitulo}</p>
        <p className="historico-referencia">comparado {referencia}</p>
      </header>
      {resumoVazio(resumo) && resumoVazio(anterior) ? (
        <p className="historico-vazio" role="status">
          Ainda sem atividade neste período. <Link to="/plano">Ver o plano</Link>
        </p>
      ) : (
        <dl className="historico-metricas">
          <Metrica
            rotulo="Tarefas finalizadas"
            valor={resumo.tarefasFinalizadas}
            atual={resumo.tarefasFinalizadas}
            anterior={anterior.tarefasFinalizadas}
          />
          <Metrica
            rotulo="Blocos concluídos"
            valor={resumo.blocosConcluidos}
            atual={resumo.blocosConcluidos}
            anterior={anterior.blocosConcluidos}
          />
          <Metrica
            rotulo="Tempo trabalhado"
            valor={formatarMinutosTrabalhados(resumo.minutosTrabalhados)}
            atual={resumo.minutosTrabalhados}
            anterior={anterior.minutosTrabalhados}
          />
          <Metrica
            rotulo="XP ganho"
            valor={`+${resumo.xpGanho} XP`}
            atual={resumo.xpGanho}
            anterior={anterior.xpGanho}
          />
        </dl>
      )}
    </section>
  )
}

export function HistoricoPage() {
  const [visao, setVisao] = useState<VisaoHistorico>('semana')
  const [formato, setFormato] = useState<FormatoHistorico>(lerFormato)
  const [dataDia, setDataDia] = useState(() => formatarDataIso(new Date()))
  const [semanaInicio, setSemanaInicio] = useState(() => inicioSemana())
  const [resumos, setResumos] = useState<Resumos | null>(null)
  const [erro, setErro] = useState<string | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [tentativa, setTentativa] = useState(0)
  const [blocos, setBlocos] = useState<Blocos>({ tipo: 'carregando' })

  useEffect(() => {
    let ativo = true
    setCarregando(true)
    setErro(null)
    const carga = visao === 'dia' ? carregarDia(dataDia) : carregarSemana(semanaInicio)
    carga
      .then((proximos) => {
        if (ativo) {
          setResumos(proximos)
        }
      })
      .catch((error) => {
        if (!ativo) {
          return
        }
        // Só o conteúdo do MESMO período é mantido; o de outro período não é mostrado (ver `conteudo`).
        setErro(mensagemErro(error, 'Não foi possível carregar o histórico.'))
      })
      .finally(() => {
        if (ativo) {
          setCarregando(false)
        }
      })
    return () => {
      ativo = false
    }
  }, [visao, dataDia, semanaInicio, tentativa])

  const hoje = formatarDataIso(new Date())
  const ehDia = visao === 'dia'
  const chaveAtual = ehDia ? `dia:${dataDia}` : `semana:${semanaInicio}`
  const conteudo = resumos?.chave === chaveAtual ? resumos : null
  const recarregando = carregando && conteudo != null
  const precisaBlocos = ehDia && formato === 'tabela'

  // Blocos concluídos só são pedidos na visão Dia em Tabela.
  useEffect(() => {
    if (!precisaBlocos) {
      return
    }
    let ativo = true
    setBlocos({ tipo: 'carregando' })
    listarExecucoes(dataDia)
      .then((resposta) => {
        if (ativo) {
          setBlocos({ tipo: 'pronto', itens: resposta.itens })
        }
      })
      .catch((error) => {
        if (ativo) {
          setBlocos({ tipo: 'erro', mensagem: mensagemErro(error, 'Não foi possível carregar os blocos do dia.') })
        }
      })
    return () => {
      ativo = false
    }
  }, [precisaBlocos, dataDia, tentativa])

  function escolherFormato(proximo: FormatoHistorico) {
    setFormato(proximo)
    guardarFormato(proximo)
  }

  function andar(direcao: -1 | 1) {
    if (ehDia) {
      setDataDia((atual) => adicionarDiasIso(atual, direcao))
    } else {
      setSemanaInicio((atual) => adicionarDiasIso(atual, direcao * 7))
    }
  }

  function irParaHoje() {
    if (ehDia) {
      setDataDia(hoje)
    } else {
      setSemanaInicio(inicioSemana())
    }
  }

  const titulo = ehDia ? tituloDiaHistorico(dataDia, hoje) : tituloSemanaHistorico(semanaInicio, inicioSemana())
  const subtitulo = ehDia ? formatarDataCurtaPtBr(dataDia) : formatarIntervaloSemana(semanaInicio)

  const cartaoResumo = conteudo ? (
    <ResumoCard
      titulo={titulo}
      subtitulo={subtitulo}
      resumo={conteudo.atual}
      anterior={conteudo.anterior}
      referencia={REFERENCIA_COMPARACAO[visao]}
    />
  ) : null

  return (
    <main className="historico-page">
      <PageHeader
        ajudaSecao="historico"
        title="Histórico"
        description="Progresso do dia e da semana"
        actions={
          <PeriodoNav
            opcoes={VISOES}
            visao={visao}
            onVisaoChange={setVisao}
            rotulo={
              ehDia
                ? formatarDataCurtaPtBr(dataDia)
                : `Semana ${formatarIntervaloSemana(semanaInicio)}`
            }
            onAnterior={() => andar(-1)}
            onProximo={() => andar(1)}
            onHoje={irParaHoje}
            rotuloAnterior={ehDia ? 'Dia anterior' : 'Semana anterior'}
            rotuloProximo={ehDia ? 'Próximo dia' : 'Próxima semana'}
            podeAvancar={!ehDia || dataDia < hoje}
          />
        }
      />

      <div className="historico-formato">
        <div className="segmented" role="radiogroup" aria-label="Formato">
          {FORMATOS.map((opcao) => (
            <button
              key={opcao.valor}
              type="button"
              role="radio"
              aria-checked={formato === opcao.valor}
              className={formato === opcao.valor ? 'segmented__item segmented__item--ativo' : 'segmented__item'}
              onClick={() => escolherFormato(opcao.valor)}
            >
              {opcao.label}
            </button>
          ))}
        </div>
      </div>

      {erro ? (
        <div className="historico-erro">
          <InlineAlert>{erro}</InlineAlert>
          <button type="button" className="btn btn--secondary btn--sm" onClick={() => setTentativa((n) => n + 1)}>
            Tentar de novo
          </button>
        </div>
      ) : null}

      {!conteudo && !erro ? <Skeleton variant="historico-metricas" /> : null}

      {conteudo ? (
        <div
          className={
            recarregando ? 'historico-conteudo historico-conteudo--recarregando' : 'historico-conteudo'
          }
          aria-busy={recarregando || undefined}
        >
          {formato === 'resumo' ? (
            <>
              {cartaoResumo}
              {!ehDia && conteudo.pontosXp ? (
                <GraficoXpSemana pontos={conteudo.pontosXp} hojeIso={hoje} />
              ) : null}
            </>
          ) : null}
          {formato === 'tabela' && !ehDia && conteudo.dias ? (
            <TabelaSemana dias={conteudo.dias} total={conteudo.atual} anterior={conteudo.anterior} />
          ) : null}
          {formato === 'tabela' && ehDia ? (
            <>
              {cartaoResumo}
              {blocos.tipo === 'carregando' ? <Skeleton variant="historico-calibracao" /> : null}
              {blocos.tipo === 'erro' ? <InlineAlert>{blocos.mensagem}</InlineAlert> : null}
              {blocos.tipo === 'pronto' ? (
                <ListaBlocosDia itens={blocos.itens} blocosConcluidosResumo={conteudo.atual.blocosConcluidos} />
              ) : null}
            </>
          ) : null}
        </div>
      ) : null}

      <CartaoCalibracao />
    </main>
  )
}
