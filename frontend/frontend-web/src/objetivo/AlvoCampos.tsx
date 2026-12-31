import { useCallback, useEffect, useState, type MouseEvent } from 'react'
import { Link } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { InlineAlert } from '../feedback/InlineAlert'
import { listarHabitos } from '../habito/api/habitoApi'
import { UNIDADE_MAX, type ObjetivoFormErros, type ObjetivoFormValues } from './validation/objetivoForm'

/** Hábito que já é a fonte salva: aparece na escolha mesmo se não vier na lista (excluído). */
export type FonteSalva = { id: string; titulo: string; unidade: string }

type Props = {
  values: ObjetivoFormValues
  onChange: (values: ObjetivoFormValues) => void
  erros: ObjetivoFormErros
  desabilitado: boolean
  fonteSalva?: FonteSalva | null
  /** Clique em "Criar hábito": quem hospeda o formulário pode confirmar o descarte antes de sair. */
  onCriarHabito?: (event: MouseEvent) => void
}

type Opcao = { id: string; titulo: string; unidade: string }

async function listarHabitosDeQuantidade(): Promise<Opcao[]> {
  const opcoes: Opcao[] = []
  let pagina = 0
  let totalPaginas = 1
  while (pagina < totalPaginas) {
    const resposta = await listarHabitos({ page: pagina, size: 100 })
    for (const habito of resposta.content) {
      if (habito.tipo === 'METRICA') {
        opcoes.push({ id: habito.id, titulo: habito.titulo, unidade: habito.unidade ?? '' })
      }
    }
    totalPaginas = resposta.page.totalPages
    pagina += 1
  }
  return opcoes
}

export function AlvoCampos({
  values,
  onChange,
  erros,
  desabilitado,
  fonteSalva,
  onCriarHabito,
}: Props) {
  const doHabito = values.alvoFonte === 'HABITO'
  const [habitos, setHabitos] = useState<Opcao[] | null>(null)
  const [erroHabitos, setErroHabitos] = useState<string | null>(null)

  const carregar = useCallback(async () => {
    setErroHabitos(null)
    try {
      setHabitos(await listarHabitosDeQuantidade())
    } catch (error) {
      setErroHabitos(error instanceof ApiError ? error.message : 'Não foi possível carregar os hábitos.')
    }
  }, [])

  useEffect(() => {
    if (doHabito) {
      void carregar()
    }
  }, [doHabito, carregar])

  const opcoes =
    fonteSalva && habitos && !habitos.some((h) => h.id === fonteSalva.id) ? [fonteSalva, ...habitos] : habitos
  const escolhido = opcoes?.find((h) => h.id === values.alvoHabitoId)
  const comAlvo =
    values.alvoValor !== '' || (doHabito ? values.alvoHabitoId !== '' : values.alvoUnidade !== '')

  return (
    <>
      <div className="field">
        <label htmlFor="objetivo-alvo-valor">Alvo (opcional)</label>
        <input
          id="objetivo-alvo-valor"
          name="alvoValor"
          type="text"
          inputMode="numeric"
          placeholder="Ex.: 12"
          value={values.alvoValor}
          disabled={desabilitado}
          aria-invalid={erros.alvoValor ? true : undefined}
          onChange={(e) => onChange({ ...values, alvoValor: e.target.value })}
        />
      </div>

      <fieldset className="objetivo-alvo-fonte">
        <legend>Como acompanhar o alvo</legend>
        {(
          [
            ['MANUAL', 'Lançar à mão'],
            ['HABITO', 'Somar de um hábito'],
          ] as const
        ).map(([fonte, rotulo]) => (
          <label key={fonte}>
            <input
              type="radio"
              name="alvoFonte"
              value={fonte}
              checked={values.alvoFonte === fonte}
              disabled={desabilitado}
              onChange={() => onChange({ ...values, alvoFonte: fonte })}
            />
            {rotulo}
          </label>
        ))}
      </fieldset>

      {!doHabito ? (
        <div className="field">
          <label htmlFor="objetivo-alvo-unidade">Unidade</label>
          <input
            id="objetivo-alvo-unidade"
            name="alvoUnidade"
            type="text"
            maxLength={UNIDADE_MAX}
            placeholder="Ex.: livros"
            value={values.alvoUnidade}
            disabled={desabilitado}
            aria-invalid={erros.alvoUnidade ? true : undefined}
            onChange={(e) => onChange({ ...values, alvoUnidade: e.target.value })}
          />
        </div>
      ) : erroHabitos ? (
        <>
          <InlineAlert>{erroHabitos}</InlineAlert>
          <button type="button" className="btn btn--ghost btn--sm" onClick={() => void carregar()}>
            Tentar de novo
          </button>
        </>
      ) : opcoes == null ? (
        <p className="plano-dia-meta">Carregando hábitos…</p>
      ) : opcoes.length === 0 ? (
        <p className="objetivo-alvo-aviso">
          Não há hábito por quantidade. <Link to="/habitos/nova" onClick={onCriarHabito}>
            Criar hábito
          </Link>
        </p>
      ) : (
        <div className="field">
          <label htmlFor="objetivo-alvo-habito">Hábito</label>
          <select
            id="objetivo-alvo-habito"
            name="alvoHabitoId"
            value={values.alvoHabitoId}
            disabled={desabilitado}
            aria-invalid={erros.alvoHabito ? true : undefined}
            onChange={(e) => onChange({ ...values, alvoHabitoId: e.target.value })}
          >
            <option value="">Escolha um hábito</option>
            {opcoes.map((habito) => (
              <option key={habito.id} value={habito.id}>
                {habito.titulo}
              </option>
            ))}
          </select>
          {escolhido ? <p className="plano-dia-meta">Unidade: {escolhido.unidade}</p> : null}
        </div>
      )}

      {comAlvo ? (
        <button
          type="button"
          className="btn btn--ghost btn--sm"
          disabled={desabilitado}
          onClick={() =>
            onChange({ ...values, alvoFonte: 'MANUAL', alvoValor: '', alvoUnidade: '', alvoHabitoId: '' })
          }
        >
          Remover alvo
        </button>
      ) : null}
    </>
  )
}
