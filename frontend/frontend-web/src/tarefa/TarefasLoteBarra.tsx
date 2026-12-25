import type { ProjetoResponse } from '../projeto/api/projetoApi'
import type { TagResponse } from '../tag/api/tagApi'
import type { AcoesTarefasLoteResponse } from './api/tarefaApi'

type Props = {
  quantidade: number
  visaoExcluidas: boolean
  ocupado: boolean
  projetos: ProjetoResponse[]
  tags: TagResponse[]
  resultado: AcoesTarefasLoteResponse | null
  onPrazo: () => void
  onSemPrazo: () => void
  onProjeto: (projetoId: string | null) => void
  onAdicionarTags: (tagIds: string[]) => void
  onRemoverTags: (tagIds: string[]) => void
  onConcluir: () => void
  onExcluir: () => void
  onRestaurar: () => void
  onLimpar: () => void
  onDispensarResultado: () => void
}

export function TarefasLoteBarra({
  quantidade,
  visaoExcluidas,
  ocupado,
  projetos,
  tags,
  resultado,
  onPrazo,
  onSemPrazo,
  onProjeto,
  onAdicionarTags,
  onRemoverTags,
  onConcluir,
  onExcluir,
  onRestaurar,
  onLimpar,
  onDispensarResultado,
}: Props) {
  const temFalhas = Boolean(resultado && resultado.falhas.length > 0)
  if (quantidade <= 0 && !temFalhas) {
    return null
  }

  const acoesHabilitadas = quantidade > 0

  return (
    <div className="tarefas-lote-barra" role="toolbar" aria-label="Ações em lote">
      {quantidade > 0 ? (
        <p className="tarefas-lote-barra__texto">
          {quantidade} selecionada{quantidade === 1 ? '' : 's'}
        </p>
      ) : null}
      <div className="tarefas-lote-barra__acoes">
        {acoesHabilitadas ? (
          visaoExcluidas ? (
            <button type="button" className="btn btn--primary" disabled={ocupado} onClick={onRestaurar}>
              Restaurar
            </button>
          ) : (
            <>
              <button type="button" className="btn btn--secondary" disabled={ocupado} onClick={onPrazo}>
                Mudar prazo
              </button>
              <button type="button" className="btn btn--secondary" disabled={ocupado} onClick={onSemPrazo}>
                Sem prazo
              </button>
              <label className="tarefas-lote-barra__campo">
                <span className="visually-hidden">Mudar projeto</span>
                <select
                  aria-label="Mudar projeto"
                  disabled={ocupado}
                  defaultValue=""
                  onChange={(e) => {
                    const valor = e.target.value
                    if (!valor) {
                      return
                    }
                    onProjeto(valor === '__sem__' ? null : valor)
                    e.target.value = ''
                  }}
                >
                  <option value="">Projeto…</option>
                  <option value="__sem__">Sem projeto</option>
                  {projetos.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.nome}
                    </option>
                  ))}
                </select>
              </label>
              <label className="tarefas-lote-barra__campo">
                <span className="visually-hidden">Adicionar tags</span>
                <select
                  aria-label="Adicionar tags"
                  disabled={ocupado || tags.length === 0}
                  defaultValue=""
                  onChange={(e) => {
                    if (e.target.value) {
                      onAdicionarTags([e.target.value])
                      e.target.value = ''
                    }
                  }}
                >
                  <option value="">Adicionar tag…</option>
                  {tags.map((t) => (
                    <option key={t.id} value={t.id}>
                      {t.nome}
                    </option>
                  ))}
                </select>
              </label>
              <label className="tarefas-lote-barra__campo">
                <span className="visually-hidden">Remover tags</span>
                <select
                  aria-label="Remover tags"
                  disabled={ocupado || tags.length === 0}
                  defaultValue=""
                  onChange={(e) => {
                    if (e.target.value) {
                      onRemoverTags([e.target.value])
                      e.target.value = ''
                    }
                  }}
                >
                  <option value="">Remover tag…</option>
                  {tags.map((t) => (
                    <option key={t.id} value={t.id}>
                      {t.nome}
                    </option>
                  ))}
                </select>
              </label>
              <button type="button" className="btn btn--secondary" disabled={ocupado} onClick={onConcluir}>
                Concluir
              </button>
              <button type="button" className="btn btn--danger" disabled={ocupado} onClick={onExcluir}>
                Excluir
              </button>
            </>
          )
        ) : null}
        {acoesHabilitadas ? (
          <button type="button" className="btn btn--ghost" disabled={ocupado} onClick={onLimpar}>
            Limpar seleção
          </button>
        ) : (
          <button type="button" className="btn btn--ghost" disabled={ocupado} onClick={onDispensarResultado}>
            Dispensar
          </button>
        )}
      </div>
      {temFalhas && resultado ? (
        <div className="tarefas-lote-barra__falhas" role="status">
          <p>
            {resultado.aplicadas.length} aplicada{resultado.aplicadas.length === 1 ? '' : 's'},{' '}
            {resultado.falhas.length} falha{resultado.falhas.length === 1 ? '' : 's'}:
          </p>
          <ul>
            {resultado.falhas.map((falha) => (
              <li key={falha.id}>
                {falha.titulo ?? falha.id}: {falha.motivo}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </div>
  )
}
