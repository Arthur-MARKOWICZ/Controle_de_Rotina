import type { DiaSemana } from '../capacidade/api/capacidadeSemanalApi'
import type { ObjetivoResumo } from '../objetivo/api/objetivoApi'
import { ObjetivoPicker } from '../objetivo/ObjetivoPicker'
import type { TagResumo } from '../tag/api/tagApi'
import { TagPicker } from '../tag/TagPicker'
import {
  ATALHOS_DIAS,
  DIAS_SEMANA_ORDEM,
  mesmoConjuntoDias,
  UNIDADE_MAXIMO,
  type HabitoFormValues,
} from './validation/habitoForm'

type Props = {
  values: HabitoFormValues
  onChange: (values: HabitoFormValues) => void
  desabilitado?: boolean
  tagIds: string[]
  tagsSelecionadas?: TagResumo[]
  onTagsChange: (tagIds: string[], tags: TagResumo[]) => void
  objetivoIds: string[]
  objetivosSelecionados?: ObjetivoResumo[]
  onObjetivosChange: (objetivoIds: string[], objetivos: ObjetivoResumo[]) => void
  /** Editando: o tipo é fixo (o servidor não aceita troca). */
  tipoFixo?: boolean
}

function alternarDia(dias: DiaSemana[], dia: DiaSemana): DiaSemana[] {
  return dias.includes(dia) ? dias.filter((d) => d !== dia) : [...dias, dia]
}

export function HabitoCampos({
  values,
  onChange,
  desabilitado = false,
  tagIds,
  tagsSelecionadas,
  onTagsChange,
  objetivoIds,
  objetivosSelecionados,
  onObjetivosChange,
  tipoFixo = false,
}: Props) {
  return (
    <>
      <TagPicker
        selectedIds={tagIds}
        selectedTags={tagsSelecionadas}
        onChange={onTagsChange}
        disabled={desabilitado}
      />
      <ObjetivoPicker
        selectedIds={objetivoIds}
        selectedObjetivos={objetivosSelecionados}
        onChange={onObjetivosChange}
        disabled={desabilitado}
      />
      <div className="field">
        <label htmlFor="habito-titulo">Título</label>
        <input
          id="habito-titulo"
          name="titulo"
          type="text"
          maxLength={120}
          value={values.titulo}
          disabled={desabilitado}
          onChange={(e) => onChange({ ...values, titulo: e.target.value })}
          required
        />
      </div>

      <div className="field">
        <label htmlFor="habito-descricao">Descrição (opcional)</label>
        <textarea
          id="habito-descricao"
          name="descricao"
          maxLength={2000}
          rows={3}
          value={values.descricao}
          disabled={desabilitado}
          onChange={(e) => onChange({ ...values, descricao: e.target.value })}
        />
      </div>

      {tipoFixo ? (
        <p className="field-hint" id="habito-tipo-fixo">
          Tipo: {values.tipo === 'METRICA' ? 'Por quantidade' : 'Por tempo'} (não pode ser alterado)
        </p>
      ) : (
        <fieldset className="field habito-tipo" disabled={desabilitado}>
          <legend>Como medir</legend>
          <div className="habito-tipo__opcoes" role="radiogroup" aria-label="Como medir">
            {(
              [
                { id: 'TEMPO', label: 'Por tempo' },
                { id: 'METRICA', label: 'Por quantidade' },
              ] as const
            ).map((opcao) => (
              <label key={opcao.id} className="habito-tipo__opcao">
                <input
                  type="radio"
                  name="tipo"
                  value={opcao.id}
                  checked={values.tipo === opcao.id}
                  onChange={() => onChange({ ...values, tipo: opcao.id })}
                />
                <span>{opcao.label}</span>
              </label>
            ))}
          </div>
        </fieldset>
      )}

      {values.tipo === 'METRICA' ? (
        <>
          <div className="field">
            <label htmlFor="habito-unidade">Unidade</label>
            <input
              id="habito-unidade"
              name="unidade"
              type="text"
              maxLength={UNIDADE_MAXIMO}
              placeholder="páginas, flexões, copos…"
              value={values.unidade}
              disabled={desabilitado}
              onChange={(e) => onChange({ ...values, unidade: e.target.value })}
              required
            />
          </div>
          <div className="field">
            <label htmlFor="habito-meta">Meta diária</label>
            <input
              id="habito-meta"
              name="metaDiaria"
              type="number"
              min={1}
              max={100000}
              step={1}
              value={values.metaDiaria}
              disabled={desabilitado}
              onChange={(e) => {
                const raw = e.target.value
                onChange({ ...values, metaDiaria: raw === '' ? '' : Number(raw) })
              }}
              required
            />
            <p className="field-hint">Quanto fechar o dia: de 1 a 100000.</p>
          </div>
        </>
      ) : (
        <>
      <div className="field">
        <label htmlFor="habito-duracao">Duração (minutos)</label>
        <input
          id="habito-duracao"
          name="duracaoMinutos"
          type="number"
          min={15}
          step={15}
          value={values.duracaoMinutos}
          disabled={desabilitado}
          onChange={(e) => {
            const raw = e.target.value
            onChange({
              ...values,
              duracaoMinutos: raw === '' ? '' : Number(raw),
            })
          }}
          required
        />
        <p className="field-hint">Múltiplos de 15, no mínimo 15.</p>
      </div>
        </>
      )}

      <fieldset className="field habito-dias" disabled={desabilitado}>
        <legend>Dias da semana</legend>
        <div className="habito-dias__atalhos">
          {ATALHOS_DIAS.map((atalho) => {
            const ativo = mesmoConjuntoDias(values.diasSemana, atalho.dias)
            return (
              <button
                key={atalho.id}
                type="button"
                aria-pressed={ativo}
                className={ativo ? 'habito-atalho habito-atalho--ativo' : 'habito-atalho'}
                onClick={() => onChange({ ...values, diasSemana: [...atalho.dias] })}
              >
                <span>{atalho.label}</span>
                <small>{atalho.intervalo}</small>
              </button>
            )
          })}
          <button
            type="button"
            className="btn btn--ghost btn--sm"
            onClick={() => onChange({ ...values, diasSemana: [] })}
          >
            Limpar
          </button>
        </div>
        <div className="habito-dias__chips" role="group" aria-label="Dias da semana">
          {DIAS_SEMANA_ORDEM.map((dia) => {
            const ativo = values.diasSemana.includes(dia.id)
            return (
              <label
                key={dia.id}
                className={ativo ? 'habito-dia-chip habito-dia-chip--ativo' : 'habito-dia-chip'}
              >
                <input
                  type="checkbox"
                  checked={ativo}
                  aria-label={dia.label}
                  onChange={() =>
                    onChange({
                      ...values,
                      diasSemana: alternarDia(values.diasSemana, dia.id),
                    })
                  }
                />
                <span aria-hidden>{dia.curto}</span>
              </label>
            )
          })}
        </div>
      </fieldset>

      <div className="field">
        <label htmlFor="habito-horario">Horário preferencial (opcional)</label>
        <div className="habito-horario-row">
          <input
            id="habito-horario"
            name="horarioPreferencial"
            type="time"
            value={values.horarioPreferencial}
            disabled={desabilitado}
            onChange={(e) => onChange({ ...values, horarioPreferencial: e.target.value })}
          />
          {values.horarioPreferencial ? (
            <button
              type="button"
              className="btn btn--ghost btn--sm"
              disabled={desabilitado}
              onClick={() => onChange({ ...values, horarioPreferencial: '' })}
            >
              Limpar horário
            </button>
          ) : null}
        </div>
        <p className="field-hint">Dica visual no plano — não fixa o horário na agenda.</p>
      </div>
    </>
  )
}
