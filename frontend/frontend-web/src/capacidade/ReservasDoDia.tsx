import type { ProjetoResponse } from '../projeto/api/projetoApi'
import type { DiaSemana } from './api/capacidadeSemanalApi'
import {
  chaveReserva,
  MINUTOS_RESERVA_MIN,
  MINUTOS_RESERVA_STEP,
  reservasDoDia,
  somaMinutosReservados,
} from './rascunhoSemana'
import type { ReservasSemana } from './useReservasSemana'

type Props = {
  dia: DiaSemana
  labelLower: string
  horas: number
  salvando: boolean
  projetosAtivos: ProjetoResponse[]
  semana: ReservasSemana
}

export function ReservasDoDia({ dia: valor, labelLower, horas, salvando, projetosAtivos, semana }: Props) {
  const {
    reservas,
    minutosDraft,
    setMinutosDraft,
    novoProjetoPorDia,
    setNovoProjetoPorDia,
    novosMinutosPorDia,
    setNovosMinutosPorDia,
    salvandoReservaId,
    criandoReservaDia,
    nomeProjeto,
    handleSalvarReserva,
    handleCriarReserva,
  } = semana
  const mapaNomeProjeto = Object.fromEntries(projetosAtivos.map((p) => [p.id, p.nome]))
  const doDia = reservasDoDia(reservas, valor)
  const soma = somaMinutosReservados(doDia)
  const capacidadeMin = horas * 60
  const projetosOcupados = new Set(doDia.map((r) => r.projetoId))
  const disponiveis = projetosAtivos.filter((p) => !projetosOcupados.has(p.id))

  return (
    <section
      className="capacidade-reservas"
      aria-label={`Reservas por projeto — ${labelLower}`}
    >
      <h3 className="capacidade-reservas__titulo">Reservas por projeto</h3>
      <p
        className={
          soma > capacidadeMin
            ? 'capacidade-reservas__total capacidade-reservas__total--excede'
            : 'capacidade-reservas__total'
        }
      >
        {soma} / {capacidadeMin} min
      </p>
      <ul className="capacidade-reservas__lista">
        {doDia.map((reserva) => {
          const nome =
            mapaNomeProjeto[reserva.projetoId] ?? nomeProjeto(reserva.projetoId)
          const draft =
            minutosDraft[chaveReserva(reserva.id)] ?? reserva.minutosReservados
          const ocupado = salvandoReservaId === reserva.id
          return (
            <li
              key={reserva.id}
              className={
                ocupado
                  ? 'capacidade-reservas__item capacidade-reservas__item--pendente'
                  : 'capacidade-reservas__item'
              }
              aria-busy={ocupado || undefined}
            >
              <span className="capacidade-reservas__nome">{nome}</span>
              <label className="capacidade-reservas__campo">
                <span className="visually-hidden">
                  Minutos reservados para {nome}
                </span>
                <input
                  type="number"
                  min={MINUTOS_RESERVA_MIN}
                  step={MINUTOS_RESERVA_STEP}
                  value={draft}
                  disabled={ocupado || salvando}
                  onChange={(e) => {
                    const n = Number(e.target.value)
                    setMinutosDraft((atual) => ({
                      ...atual,
                      [chaveReserva(reserva.id)]: Number.isFinite(n) ? n : 0,
                    }))
                  }}
                  aria-label={`Minutos reservados para ${nome}`}
                />
                <span aria-hidden="true">min</span>
              </label>
              <button
                type="button"
                className="btn btn--ghost btn--sm"
                disabled={ocupado || salvando}
                aria-busy={ocupado}
                aria-label={`Salvar reserva de ${nome}`}
                onClick={() => void handleSalvarReserva(reserva)}
              >
                {ocupado ? '…' : 'Salvar'}
              </button>
            </li>
          )
        })}
      </ul>
      {disponiveis.length > 0 ? (
        <div className="capacidade-reservas__nova">
          <label className="capacidade-reservas__campo">
            <span className="visually-hidden">Projeto para {labelLower}</span>
            <select
              value={novoProjetoPorDia[valor] ?? ''}
              disabled={criandoReservaDia === valor || salvando}
              onChange={(e) =>
                setNovoProjetoPorDia((atual) => ({
                  ...atual,
                  [valor]: e.target.value,
                }))
              }
              aria-label={`Projeto para reservar em ${labelLower}`}
            >
              <option value="">Projeto…</option>
              {disponiveis.map((projeto) => (
                <option key={projeto.id} value={projeto.id}>
                  {projeto.nome}
                </option>
              ))}
            </select>
          </label>
          <label className="capacidade-reservas__campo">
            <span className="visually-hidden">Minutos novos em {labelLower}</span>
            <input
              type="number"
              min={MINUTOS_RESERVA_MIN}
              step={MINUTOS_RESERVA_STEP}
              value={novosMinutosPorDia[valor] ?? 60}
              disabled={criandoReservaDia === valor || salvando}
              onChange={(e) => {
                const n = Number(e.target.value)
                setNovosMinutosPorDia((atual) => ({
                  ...atual,
                  [valor]: Number.isFinite(n) ? n : 60,
                }))
              }}
              aria-label={`Minutos da nova reserva em ${labelLower}`}
            />
          </label>
          <button
            type="button"
            className="btn btn--ghost btn--sm"
            disabled={
              !novoProjetoPorDia[valor] ||
              criandoReservaDia === valor ||
              salvando
            }
            aria-busy={criandoReservaDia === valor}
            onClick={() => void handleCriarReserva(valor)}
          >
            {criandoReservaDia === valor ? '…' : 'Add'}
          </button>
        </div>
      ) : null}
    </section>
  )
}
