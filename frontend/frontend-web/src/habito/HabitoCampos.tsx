import { useEffect, useState } from 'react'

import type { DiaSemana } from '../capacidade/api/capacidadeSemanalApi'
import type { ObjetivoResumo } from '../objetivo/api/objetivoApi'
import { ObjetivoPicker } from '../objetivo/ObjetivoPicker'
import type { TagResumo } from '../tag/api/tagApi'
import { formatarCapacidadeMinutos } from '../planner/data'
import { TagPicker } from '../tag/TagPicker'
import {
  ANTECEDENCIAS_LEMBRETE,
  ATALHOS_DIAS,
  DIAS_SEMANA_ORDEM,
  horaDoLembrete,
  mesmoConjuntoDias,
  UNIDADE_MAXIMO,
  type HabitoFormErros,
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
  /** Erros de validação por campo (mostrados abaixo de cada campo). */
  erros?: HabitoFormErros
  /** Chamado com o campo editado; o pai remove só esse erro. */
  onErroLimpo?: (campo: keyof HabitoFormErros) => void
  /** Mostra só os campos de uma seção (página do hábito); sem isso, o formulário inteiro. */
  secao?: SecaoHabito
}

export type SecaoHabito = 'medir' | 'agenda' | 'lembretes' | 'descricao'

const DURACOES_ATALHO = [15, 30, 45, 60, 90]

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
  erros = {},
  onErroLimpo,
  secao,
}: Props) {
  const ver = (s: SecaoHabito) => !secao || secao === s
  const [avisoLimpou, setAvisoLimpou] = useState(false)
  // Valor inicial fora dos atalhos (ex.: 75 ao editar) abre "Outro" já preenchido.
  const [outroAberto, setOutroAberto] = useState(
    () => typeof values.duracaoMinutos === 'number' && !DURACOES_ATALHO.includes(values.duracaoMinutos),
  )
  const dur = values.duracaoMinutos
  const totalLegivel =
    typeof dur === 'number' && Number.isInteger(dur) && dur >= 15 && dur % 15 === 0
      ? formatarCapacidadeMinutos(dur)
      : ''
  // Calculado só na montagem: não reabre nem fecha sozinho enquanto o usuário digita.
  const [organizacaoAberta, setOrganizacaoAberta] = useState(
    () => tagIds.length > 0 || objetivoIds.length > 0 || values.descricao !== '',
  )
  const erroDescricao = erros.descricao
  useEffect(() => {
    if (erroDescricao) {
      setOrganizacaoAberta(true)
    }
  }, [erroDescricao])
  const horario = values.horarioPreferencial
  const lembretes = values.lembretesMinutosAntes
  const semHorario = !horario
  const ligado = lembretes.length > 0

  const camposDoTipo: (keyof HabitoFormErros)[] = ['unidade', 'metaDiaria', 'duracaoMinutos']

  /** Repassa a mudança e limpa o erro dos campos que mudaram (trocar o tipo limpa os campos do tipo). */
  function mudar(novo: HabitoFormValues) {
    onChange(novo)
    if (!onErroLimpo) {
      return
    }
    ;(Object.keys(erros) as (keyof HabitoFormErros)[]).forEach((campo) => {
      const mudou = novo.tipo !== values.tipo ? camposDoTipo.includes(campo) : String(novo[campo]) !== String(values[campo])
      if (mudou) {
        onErroLimpo(campo)
      }
    })
  }

  /** Atributos de acessibilidade de um controle com possível erro. */
  function atributosErro(campo: keyof HabitoFormErros, idErro: string) {
    return erros[campo]
      ? { 'aria-invalid': true as const, 'aria-describedby': idErro }
      : {}
  }

  function mensagemErro(campo: keyof HabitoFormErros, idErro: string) {
    return erros[campo] ? (
      <p id={idErro} className="field-error">
        {erros[campo]}
      </p>
    ) : null
  }

  function mudarHorario(novo: string) {
    if (novo) {
      setAvisoLimpou(false)
      mudar({ ...values, horarioPreferencial: novo })
      return
    }
    setAvisoLimpou(ligado)
    mudar({ ...values, horarioPreferencial: '', lembretesMinutosAntes: [] })
  }

  function alternarLembrete(minutos: number) {
    const novos = lembretes.includes(minutos)
      ? lembretes.filter((m) => m !== minutos)
      : [...lembretes, minutos].sort((a, b) => a - b)
    mudar({ ...values, lembretesMinutosAntes: novos })
  }

  return (
    <>
      {ver('medir') ? (
        <>
      <div className="field">
        <label htmlFor="habito-titulo">Título</label>
        <input
          id="habito-titulo"
          name="titulo"
          type="text"
          maxLength={120}
          value={values.titulo}
          disabled={desabilitado}
          onChange={(e) => mudar({ ...values, titulo: e.target.value })}
          required
          autoFocus={!tipoFixo}
          {...atributosErro('titulo', 'habito-titulo-erro')}
        />
        {mensagemErro('titulo', 'habito-titulo-erro')}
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
                  onChange={() => mudar({ ...values, tipo: opcao.id })}
                />
                <span>{opcao.label}</span>
              </label>
            ))}
          </div>
          <p className="field-hint">Depois de criado, não dá para trocar entre tempo e quantidade.</p>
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
              onChange={(e) => mudar({ ...values, unidade: e.target.value })}
              required
              {...atributosErro('unidade', 'habito-unidade-erro')}
            />
            {mensagemErro('unidade', 'habito-unidade-erro')}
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
                mudar({ ...values, metaDiaria: raw === '' ? '' : Number(raw) })
              }}
              required
              {...atributosErro('metaDiaria', 'habito-meta-erro')}
            />
            {mensagemErro('metaDiaria', 'habito-meta-erro')}
            <p className="field-hint">Quanto você quer alcançar por dia (1 a 100.000).</p>
          </div>
        </>
      ) : (
        <>
      <div className="field">
        <span id="habito-duracao-rotulo">Duração</span>
        <div className="habito-duracao" role="group" aria-labelledby="habito-duracao-rotulo">
          {DURACOES_ATALHO.map((min, i) => {
            const ativo = !outroAberto && values.duracaoMinutos === min
            return (
              <button
                key={min}
                id={i === 0 && !outroAberto ? 'habito-duracao' : undefined}
                {...(i === 0 && !outroAberto ? atributosErro('duracaoMinutos', 'habito-duracao-erro') : {})}
                type="button"
                disabled={desabilitado}
                aria-pressed={ativo}
                className={ativo ? 'habito-atalho habito-atalho--ativo' : 'habito-atalho'}
                onClick={() => {
                  setOutroAberto(false)
                  mudar({ ...values, duracaoMinutos: min })
                }}
              >
                {min}
              </button>
            )
          })}
          <button
            type="button"
            disabled={desabilitado}
            aria-pressed={outroAberto}
            className={outroAberto ? 'habito-atalho habito-atalho--ativo' : 'habito-atalho'}
            onClick={() => setOutroAberto(true)}
          >
            Outro
          </button>
          {outroAberto ? (
            <input
              id="habito-duracao"
              className="habito-duracao__outro"
              name="duracaoMinutos"
              type="number"
              aria-label="Duração (minutos)"
              min={15}
              step={15}
              value={values.duracaoMinutos}
              disabled={desabilitado}
              onChange={(e) => {
                const raw = e.target.value
                mudar({ ...values, duracaoMinutos: raw === '' ? '' : Number(raw) })
              }}
              required
              {...atributosErro('duracaoMinutos', 'habito-duracao-erro')}
            />
          ) : null}
          {totalLegivel ? <span className="habito-duracao__total">{totalLegivel}</span> : null}
        </div>
        {mensagemErro('duracaoMinutos', 'habito-duracao-erro')}
        <p className="field-hint">Múltiplos de 15, no mínimo 15.</p>
      </div>
        </>
      )}
        </>
      ) : null}

      {ver('agenda') ? (
        <>
      <fieldset
        className="field habito-dias"
        disabled={desabilitado}
        {...atributosErro('diasSemana', 'habito-dias-erro')}
      >
        <legend>Dias da semana</legend>
        {mensagemErro('diasSemana', 'habito-dias-erro')}
        <div className="habito-dias__atalhos">
          {ATALHOS_DIAS.map((atalho, i) => {
            const ativo = mesmoConjuntoDias(values.diasSemana, atalho.dias)
            return (
              <button
                key={atalho.id}
                id={i === 0 ? 'habito-dias-atalho' : undefined}
                {...(i === 0 ? atributosErro('diasSemana', 'habito-dias-erro') : {})}
                type="button"
                aria-pressed={ativo}
                className={ativo ? 'habito-atalho habito-atalho--ativo' : 'habito-atalho'}
                onClick={() => mudar({ ...values, diasSemana: [...atalho.dias] })}
              >
                <span>{atalho.label}</span>
                <small>{atalho.intervalo}</small>
              </button>
            )
          })}
          <button
            type="button"
            className="btn btn--ghost btn--sm"
            onClick={() => mudar({ ...values, diasSemana: [] })}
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
                    mudar({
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
            onChange={(e) => mudarHorario(e.target.value)}
            {...atributosErro('horarioPreferencial', 'habito-horario-erro')}
          />
          {values.horarioPreferencial ? (
            <button
              type="button"
              className="btn btn--ghost btn--sm"
              disabled={desabilitado}
              onClick={() => mudarHorario('')}
            >
              Limpar horário
            </button>
          ) : null}
        </div>
        {mensagemErro('horarioPreferencial', 'habito-horario-erro')}
        <p className="field-hint">Usado como sugestão no plano e para lembretes no celular.</p>
        {avisoLimpou ? (
          <p className="habito-lembretes__aviso" role="status">
            Ao limpar o horário, os lembretes foram removidos.
          </p>
        ) : null}
      </div>
        </>
      ) : null}

      {ver('lembretes') ? (
      <fieldset
        className={semHorario ? 'habito-lembretes habito-lembretes--off' : 'habito-lembretes'}
        disabled={desabilitado || semHorario}
      >
        <legend className="habito-lembretes__titulo">Avisar no celular</legend>
        <label className="habito-lembretes__switch">
          <input
            type="checkbox"
            role="switch"
            aria-label="Avisar no celular"
            checked={ligado}
            onChange={() => mudar({ ...values, lembretesMinutosAntes: ligado ? [] : [0] })}
          />
          <span aria-hidden className="habito-lembretes__trilho" />
        </label>
        {semHorario ? (
          <p className="field-hint habito-lembretes__dica">
            Defina um horário preferencial para ativar.
          </p>
        ) : (
          ANTECEDENCIAS_LEMBRETE.map(({ minutos, rotulo }) => {
            const { hora, diaAnterior } = horaDoLembrete(horario, minutos)
            return (
              <div key={minutos} className="habito-lembretes__linha">
                <label>
                  <input
                    type="checkbox"
                    checked={lembretes.includes(minutos)}
                    onChange={() => alternarLembrete(minutos)}
                  />
                  <span>{rotulo}</span>
                </label>
                <span className="habito-lembretes__hora">
                  {hora}
                  {diaAnterior ? ' (dia anterior)' : ''}
                </span>
              </div>
            )
          })
        )}
      </fieldset>
      ) : null}

      {ver('descricao') ? (
      <details
        className="habito-organizacao"
        open={secao ? true : organizacaoAberta}
        onToggle={(e) => setOrganizacaoAberta(e.currentTarget.open)}
      >
        {secao ? null : <summary>Organização (opcional)</summary>}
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
          <label htmlFor="habito-descricao">Descrição (opcional)</label>
          <textarea
            id="habito-descricao"
            name="descricao"
            maxLength={2000}
            rows={3}
            value={values.descricao}
            disabled={desabilitado}
            onChange={(e) => mudar({ ...values, descricao: e.target.value })}
            {...atributosErro('descricao', 'habito-descricao-erro')}
          />
          {mensagemErro('descricao', 'habito-descricao-erro')}
        </div>
      </details>
      ) : null}
    </>
  )
}
