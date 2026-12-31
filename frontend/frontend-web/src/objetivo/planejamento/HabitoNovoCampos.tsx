import {
  ATALHOS_DIAS,
  DIAS_SEMANA_ORDEM,
  UNIDADE_MAXIMO,
  type HabitoFormErros,
  type HabitoFormValues,
} from '../../habito/validation/habitoForm'
import { ErroCampo } from './PassoMetas'

type Props = {
  /** Prefixo dos `id` e `name`: há um formulário por meta. */
  prefixo: string
  values: HabitoFormValues
  erros: HabitoFormErros
  onChange: (values: HabitoFormValues) => void
}

/** Só o necessário para criar o hábito; o resto se ajusta depois, na página dele. */
export function HabitoNovoCampos({ prefixo, values, erros, onChange }: Props) {
  const numero = (texto: string) => (texto === '' ? ('' as const) : Number(texto))
  const metrica = values.tipo === 'METRICA'
  return (
    <div className="planejar-habito">
      <div className="field">
        <label htmlFor={`${prefixo}-titulo`}>Título do hábito</label>
        <input
          id={`${prefixo}-titulo`}
          type="text"
          maxLength={120}
          value={values.titulo}
          aria-invalid={erros.titulo ? true : undefined}
          onChange={(e) => onChange({ ...values, titulo: e.target.value })}
        />
        <ErroCampo id={`${prefixo}-titulo-erro`}>{erros.titulo}</ErroCampo>
      </div>

      <fieldset className="planejar-opcoes">
        <legend>Como medir</legend>
        {(
          [
            ['TEMPO', 'Por tempo'],
            ['METRICA', 'Por quantidade'],
          ] as const
        ).map(([tipo, rotulo]) => (
          <label key={tipo} className="planejar-opcao">
            <input
              type="radio"
              name={`${prefixo}-tipo`}
              checked={values.tipo === tipo}
              onChange={() => onChange({ ...values, tipo })}
            />
            {rotulo}
          </label>
        ))}
      </fieldset>

      {metrica ? (
        <>
          <div className="field">
            <label htmlFor={`${prefixo}-unidade`}>Unidade do hábito</label>
            <input
              id={`${prefixo}-unidade`}
              type="text"
              maxLength={UNIDADE_MAXIMO}
              placeholder="Ex.: km"
              value={values.unidade}
              aria-invalid={erros.unidade ? true : undefined}
              onChange={(e) => onChange({ ...values, unidade: e.target.value })}
            />
            <ErroCampo id={`${prefixo}-unidade-erro`}>{erros.unidade}</ErroCampo>
          </div>
          <div className="field">
            <label htmlFor={`${prefixo}-meta`}>Alvo diário</label>
            <input
              id={`${prefixo}-meta`}
              type="number"
              min={1}
              value={values.metaDiaria}
              aria-invalid={erros.metaDiaria ? true : undefined}
              onChange={(e) => onChange({ ...values, metaDiaria: numero(e.target.value) })}
            />
            <ErroCampo id={`${prefixo}-meta-erro`}>{erros.metaDiaria}</ErroCampo>
          </div>
        </>
      ) : (
        <div className="field">
          <label htmlFor={`${prefixo}-duracao`}>Duração (minutos)</label>
          <input
            id={`${prefixo}-duracao`}
            type="number"
            min={15}
            step={15}
            value={values.duracaoMinutos}
            aria-invalid={erros.duracaoMinutos ? true : undefined}
            onChange={(e) => onChange({ ...values, duracaoMinutos: numero(e.target.value) })}
          />
          <ErroCampo id={`${prefixo}-duracao-erro`}>{erros.duracaoMinutos}</ErroCampo>
        </div>
      )}

      <fieldset className="planejar-opcoes">
        <legend>Dias da semana</legend>
        {ATALHOS_DIAS.map((atalho) => (
          <button
            key={atalho.id}
            type="button"
            className="btn btn--ghost btn--sm"
            onClick={() => onChange({ ...values, diasSemana: atalho.dias })}
          >
            {atalho.label}
          </button>
        ))}
        {DIAS_SEMANA_ORDEM.map((dia) => (
          <label key={dia.id} className="planejar-opcao">
            <input
              type="checkbox"
              aria-label={dia.label}
              checked={values.diasSemana.includes(dia.id)}
              onChange={(e) =>
                onChange({
                  ...values,
                  diasSemana: e.target.checked
                    ? [...values.diasSemana, dia.id]
                    : values.diasSemana.filter((d) => d !== dia.id),
                })
              }
            />
            {dia.curto}
          </label>
        ))}
        <ErroCampo id={`${prefixo}-dias-erro`}>{erros.diasSemana}</ErroCampo>
      </fieldset>
    </div>
  )
}
