import type { ItemExecucaoResponse } from '../execucao/api/execucaoApi'
import { tituloDoItemExecucao } from '../execucao/api/execucaoApi'
import type { HistoricoResumoResponse } from './api/historicoApi'
import { formatarDiaSemanaCurto, formatarMinutosTrabalhados } from './formatacao'
import { Variacao } from './Variacao'

function dataCurta(iso: string): string {
  const [, mes, dia] = iso.split('-')
  return `${dia}/${mes}`
}

/** Uma linha por dia da semana, mais total e variação contra a semana anterior. */
export function TabelaSemana({
  dias,
  total,
  anterior,
}: {
  dias: HistoricoResumoResponse[]
  total: HistoricoResumoResponse
  anterior: HistoricoResumoResponse
}) {
  return (
    <section className="historico-card card" aria-labelledby="historico-tabela-titulo">
      <h2 id="historico-tabela-titulo">Dias da semana</h2>
      <div className="historico-tabela__rolagem">
        <table className="historico-tabela">
          <thead>
            <tr>
              <th scope="col">Dia</th>
              <th scope="col">Tarefas</th>
              <th scope="col">Blocos</th>
              <th scope="col">Tempo</th>
              <th scope="col">XP</th>
            </tr>
          </thead>
          <tbody>
            {dias.map((dia) => (
              <tr key={dia.periodo.inicio}>
                <th scope="row">
                  {formatarDiaSemanaCurto(dia.periodo.inicio)} {dataCurta(dia.periodo.inicio)}
                </th>
                <td>{dia.tarefasFinalizadas}</td>
                <td>{dia.blocosConcluidos}</td>
                <td>{formatarMinutosTrabalhados(dia.minutosTrabalhados)}</td>
                <td>+{dia.xpGanho}</td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th scope="row">Total</th>
              <td>{total.tarefasFinalizadas}</td>
              <td>{total.blocosConcluidos}</td>
              <td>{formatarMinutosTrabalhados(total.minutosTrabalhados)}</td>
              <td>+{total.xpGanho}</td>
            </tr>
            <tr>
              <th scope="row">Variação vs semana passada</th>
              <td>
                <Variacao atual={total.tarefasFinalizadas} anterior={anterior.tarefasFinalizadas} />
              </td>
              <td>
                <Variacao atual={total.blocosConcluidos} anterior={anterior.blocosConcluidos} />
              </td>
              <td>
                <Variacao atual={total.minutosTrabalhados} anterior={anterior.minutosTrabalhados} />
              </td>
              <td>
                <Variacao atual={total.xpGanho} anterior={anterior.xpGanho} />
              </td>
            </tr>
          </tfoot>
        </table>
      </div>
    </section>
  )
}

function horaDe(iso: string | null): string {
  if (!iso) {
    return '—'
  }
  return new Date(iso).toLocaleTimeString('pt-BR', {
    hour: '2-digit',
    minute: '2-digit',
    timeZone: 'America/Sao_Paulo',
  })
}

/**
 * Blocos do plano aprovado do dia (visão Dia em Tabela). O resumo conta por data de conclusão e a
 * lista vem do plano aprovado do dia; quando os números divergem, avisamos.
 */
export function ListaBlocosDia({
  itens,
  blocosConcluidosResumo,
}: {
  itens: ItemExecucaoResponse[]
  blocosConcluidosResumo: number
}) {
  const concluidos = itens.filter((item) => item.execucao.status === 'CONCLUIDO')
  return (
    <section className="historico-card card" aria-labelledby="historico-blocos-titulo">
      <h2 id="historico-blocos-titulo">Blocos do plano aprovado deste dia</h2>
      {concluidos.length !== blocosConcluidosResumo ? (
        <p className="historico-referencia" role="note">
          O resumo conta {blocosConcluidosResumo} {blocosConcluidosResumo === 1 ? 'bloco concluído' : 'blocos concluídos'} neste
          dia (por data de conclusão); esta lista mostra {concluidos.length}, só do plano aprovado do dia.
        </p>
      ) : null}
      {concluidos.length === 0 ? (
        <p className="historico-vazio" role="status">
          Nenhum bloco concluído neste dia.
        </p>
      ) : (
        <div className="historico-tabela__rolagem">
          <table className="historico-tabela">
            <thead>
              <tr>
                <th scope="col">Bloco</th>
                <th scope="col">Duração</th>
                <th scope="col">Concluído às</th>
              </tr>
            </thead>
            <tbody>
              {concluidos.map((item) => (
                <tr key={item.bloco.id}>
                  <th scope="row">{tituloDoItemExecucao(item)}</th>
                  <td>{formatarMinutosTrabalhados(item.bloco.duracaoMinutos)}</td>
                  <td>{horaDe(item.execucao.concluidoEm)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
