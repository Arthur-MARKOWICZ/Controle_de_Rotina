import type { TarefaResponse } from './api/tarefaApi'
import { FORM_ID } from './useTarefaFicha'

type Props = {
  modo: 'criar' | 'editar'
  tarefa: TarefaResponse | null
  deletada: boolean
  enviando: boolean
  excluindo: boolean
  restaurando: boolean
  onRestaurar: () => Promise<void>
  onExcluir: () => Promise<void>
  onCancelar: () => Promise<void>
}

/** Ações da ficha no modo metadados. */
export function TarefaRodape({
  modo,
  tarefa,
  deletada,
  enviando,
  excluindo,
  restaurando,
  onRestaurar,
  onExcluir,
  onCancelar,
}: Props) {
  return (
    <>
      {modo === 'editar' && tarefa ? (
        deletada ? (
          <button
            type="button"
            className="btn btn--primary"
            disabled={restaurando}
            onClick={() => void onRestaurar()}
          >
            {restaurando ? 'Restaurando…' : 'Restaurar tarefa'}
          </button>
        ) : (
          <button
            type="button"
            className="btn btn--ghost btn--danger tarefa-ficha__excluir"
            disabled={excluindo}
            onClick={() => void onExcluir()}
          >
            {excluindo ? 'Excluindo…' : 'Excluir tarefa'}
          </button>
        )
      ) : null}
      <button type="button" className="btn btn--secondary" onClick={() => void onCancelar()}>
        Cancelar
      </button>
      {!deletada && (modo === 'criar' || tarefa) ? (
        <button
          type="submit"
          form={FORM_ID}
          className="btn btn--primary"
          disabled={enviando}
          aria-busy={enviando}
        >
          {enviando ? 'Salvando…' : modo === 'criar' ? 'Criar tarefa' : 'Salvar'}
        </button>
      ) : null}
    </>
  )
}
