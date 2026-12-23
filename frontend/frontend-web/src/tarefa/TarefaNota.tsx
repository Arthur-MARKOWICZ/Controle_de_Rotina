import type { Ref } from 'react'

type Props = {
  descricao: string
  onChange: (descricao: string) => void
  textareaRef: Ref<HTMLTextAreaElement>
}

export function TarefaNota({ descricao, onChange, textareaRef }: Props) {
  return (
    <div className="tarefa-nota">
      <label className="visually-hidden" htmlFor="tarefa-nota-descricao">
        Descrição
      </label>
      <textarea
        ref={textareaRef}
        id="tarefa-nota-descricao"
        className="tarefa-nota__textarea"
        maxLength={2000}
        value={descricao}
        onChange={(e) => onChange(e.target.value)}
        placeholder="Escreva a descrição da tarefa…"
      />
      <p className="tarefa-nota__contador" aria-live="polite">
        {descricao.length}/2000
      </p>
    </div>
  )
}
