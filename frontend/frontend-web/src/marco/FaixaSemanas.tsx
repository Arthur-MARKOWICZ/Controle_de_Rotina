import { formatarIntervaloSemana, parseDataIsoLocal } from '../capacidade/semana'
import type { SemanasCumpridasResponse } from './api/marcoApi'

type Semanas = SemanasCumpridasResponse['semanas']

/** Com menos semanas que isso, o nome do mês não cabe embaixo delas em 360px. */
const MIN_SEMANAS_ROTULO = 3

/** Semanas seguidas que começam no mesmo mês. */
function agruparPorMes(semanas: Semanas): { mes: string; quantidade: number }[] {
  const grupos: { mes: string; quantidade: number }[] = []
  for (const { inicio } of semanas) {
    const mes = inicio.slice(0, 7)
    const ultimo = grupos.at(-1)
    if (ultimo?.mes === mes) {
      ultimo.quantidade += 1
    } else {
      grupos.push({ mes, quantidade: 1 })
    }
  }
  return grupos
}

function nomeCurtoMes(mes: string): string {
  return parseDataIsoLocal(`${mes}-01`).toLocaleDateString('pt-BR', { month: 'short' }).replace('.', '')
}

/** Uma coluna por semana, preenchida quando foi cumprida, com tabela equivalente para leitor de tela. */
export function FaixaSemanas({ semanas }: { semanas: Semanas }) {
  return (
    <>
      <div className="marcos-faixa" aria-hidden="true">
        {semanas.map(({ inicio, cumprida }) => (
          <span
            key={inicio}
            className={cumprida ? 'marcos-faixa__semana marcos-faixa__semana--cumprida' : 'marcos-faixa__semana'}
          />
        ))}
        {agruparPorMes(semanas).map(({ mes, quantidade }) => (
          <span key={mes} className="marcos-faixa__mes" style={{ gridColumn: `span ${quantidade}` }}>
            {quantidade >= MIN_SEMANAS_ROTULO ? nomeCurtoMes(mes) : null}
          </span>
        ))}
      </div>

      {/* A classe fica no div: uma tabela não encolhe para 1px e criaria rolagem vazia. */}
      <div className="visually-hidden">
        <table aria-label="Últimas semanas">
          <thead>
            <tr>
              <th scope="col">Semana</th>
              <th scope="col">Situação</th>
            </tr>
          </thead>
          <tbody>
            {semanas.map(({ inicio, cumprida }) => (
              <tr key={inicio}>
                <td>{formatarIntervaloSemana(inicio)}</td>
                <td>{cumprida ? 'Cumprida' : 'Não cumprida'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}
