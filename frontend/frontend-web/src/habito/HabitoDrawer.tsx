import { useCallback, useState, type FormEvent } from 'react'
import { useLocation, useNavigate, useOutletContext } from 'react-router-dom'

import { ApiError } from '../auth/api/authApi'
import { Drawer } from '../feedback/Drawer'
import { InlineAlert } from '../feedback/InlineAlert'
import { useToast } from '../feedback/ToastProvider'
import type { ObjetivoResumo } from '../objetivo/api/objetivoApi'
import type { TagResumo } from '../tag/api/tagApi'
import { criarHabito, type HabitoResponse } from './api/habitoApi'
import { HabitoCampos } from './HabitoCampos'
import { focarControle } from './focarControle'
import {
  formularioAlterado,
  HABITO_FORM_VAZIO,
  lembretesParaEnvio,
  errosEmOrdem,
  validarHabitoForm,
  type HabitoFormErros,
  type HabitoFormValues,
} from './validation/habitoForm'

export type HabitosOutletContext = {
  aoCriar: (habito: HabitoResponse) => void
}

/** `location.state` aceito pelas rotas do drawer. */
export type HabitoDrawerState = {
  /** Aberto a partir da lista: fechar volta no histórico em vez de empilhar `/habitos`. */
  daLista?: boolean
}

const FORM_ID = 'habito-drawer-form'

function mensagemErro(error: unknown, fallback: string): string {
  return error instanceof ApiError ? error.message : fallback
}

export function HabitoDrawer() {
  const navigate = useNavigate()
  const location = useLocation()
  const estado = (location.state ?? {}) as HabitoDrawerState
  const { aoCriar } = useOutletContext<HabitosOutletContext>()
  const toast = useToast()

  const [values, setValues] = useState<HabitoFormValues>(HABITO_FORM_VAZIO)
  const [tagIds, setTagIds] = useState<string[]>([])
  const [tagsSelecionadas, setTagsSelecionadas] = useState<TagResumo[]>([])
  const [objetivoIds, setObjetivoIds] = useState<string[]>([])
  const [objetivosSelecionados, setObjetivosSelecionados] = useState<ObjetivoResumo[]>([])
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [errosCampo, setErrosCampo] = useState<HabitoFormErros>({})
  const [resumoAberto, setResumoAberto] = useState(false)
  const [aberto, setAberto] = useState(true)
  const [confirmandoSaida, setConfirmandoSaida] = useState(false)

  const alterado = formularioAlterado(
    { values: HABITO_FORM_VAZIO, tagIds: [], objetivoIds: [] },
    { values, tagIds, objetivoIds },
  )

  const voltarParaLista = useCallback(() => {
    if (estado.daLista) {
      navigate(-1)
      return
    }
    navigate({ pathname: '/habitos', search: location.search }, { replace: true })
  }, [estado.daLista, location.search, navigate])

  function pedirFechar() {
    if (!aberto || confirmandoSaida || enviando) {
      return
    }
    if (alterado) {
      setConfirmandoSaida(true)
      return
    }
    setAberto(false)
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setErro(null)

    const validacao = validarHabitoForm(values)
    const lista = errosEmOrdem(validacao)
    setErrosCampo(validacao)
    if (lista.length > 0) {
      focarControle(lista[0].idControle)
      return
    }

    const descricao = values.descricao.trim()
    const campos =
      values.tipo === 'METRICA'
        ? { unidade: values.unidade.trim(), metaDiaria: values.metaDiaria as number }
        : { duracaoMinutos: values.duracaoMinutos as number }

    setEnviando(true)
    try {
      const criado = await criarHabito({
        titulo: values.titulo.trim(),
        descricao: descricao || null,
        diasSemana: values.diasSemana,
        horarioPreferencial: values.horarioPreferencial.trim() || null,
        lembretesMinutosAntes: lembretesParaEnvio(values),
        tagIds,
        objetivoIds,
        tipo: values.tipo,
        ...campos,
      })
      // Captura o search agora: ao clicar em "Abrir" o drawer já foi desmontado.
      const search = location.search
      toast.success('Hábito criado', {
        action: {
          label: 'Abrir',
          onClick: () => navigate({ pathname: `/habitos/${criado.id}`, search }),
        },
      })
      aoCriar(criado)
      setAberto(false)
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível salvar o hábito. Tente novamente.'))
    } finally {
      setEnviando(false)
    }
  }

  const listaErros = errosEmOrdem(errosCampo)

  const rodape = confirmandoSaida ? (
    <>
      <span className="habito-rodape__aviso" role="alert">
        Descartar?
      </span>
      <button
        type="button"
        className="btn btn--secondary"
        autoFocus
        onClick={() => setConfirmandoSaida(false)}
      >
        Continuar editando
      </button>
      <button type="button" className="btn btn--danger" onClick={() => setAberto(false)}>
        Descartar
      </button>
    </>
  ) : (
    <>
      {alterado ? (
        <span className="habito-rodape__aviso" role="status">
          ● Alterações não salvas
        </span>
      ) : null}
      <button type="button" className="btn btn--secondary" onClick={pedirFechar}>
        Cancelar
      </button>
      <button
        type="submit"
        form={FORM_ID}
        className="btn btn--primary"
        disabled={enviando}
        aria-busy={enviando}
      >
        {enviando ? 'Salvando…' : 'Criar hábito'}
      </button>
    </>
  )

  return (
    <Drawer
      open={aberto}
      title="Novo hábito"
      onClose={pedirFechar}
      onExited={voltarParaLista}
      footer={rodape}
    >
      <p className="tarefa-drawer__subtitulo">
        O hábito inicia ativo e entra no plano nos dias escolhidos.
      </p>
      <form id={FORM_ID} className="habito-form" onSubmit={(e) => void handleSubmit(e)} noValidate>
        {listaErros.length > 0 ? (
          <div
            className={resumoAberto ? 'habito-resumo habito-resumo--aberto' : 'habito-resumo'}
            role="alert"
          >
            <div className="habito-resumo__topo">
              <strong>
                {listaErros.length === 1
                  ? '1 campo precisa de atenção'
                  : `${listaErros.length} campos precisam de atenção`}
              </strong>
              <button
                type="button"
                className="btn btn--ghost btn--sm habito-resumo__ver"
                aria-expanded={resumoAberto}
                onClick={() => setResumoAberto((v) => !v)}
              >
                {resumoAberto ? 'Ocultar' : 'Ver'}
              </button>
            </div>
            <ul>
              {listaErros.map((e) => (
                <li key={e.campo}>
                  <button
                    type="button"
                    className="habito-resumo__item"
                    onClick={() => focarControle(e.idControle)}
                  >
                    {e.rotulo}
                  </button>
                </li>
              ))}
            </ul>
          </div>
        ) : null}
        <HabitoCampos
          erros={errosCampo}
          onErroLimpo={(campo) =>
            setErrosCampo((atuais) => {
              const { [campo]: _removido, ...resto } = atuais
              return resto
            })
          }
          values={values}
          onChange={setValues}
          tagIds={tagIds}
          tagsSelecionadas={tagsSelecionadas}
          onTagsChange={(ids, tags) => {
            setTagIds(ids)
            setTagsSelecionadas(tags)
          }}
          objetivoIds={objetivoIds}
          objetivosSelecionados={objetivosSelecionados}
          onObjetivosChange={(ids, objetivos) => {
            setObjetivoIds(ids)
            setObjetivosSelecionados(objetivos)
          }}
        />
        {erro ? <InlineAlert>{erro}</InlineAlert> : null}
      </form>
    </Drawer>
  )
}
