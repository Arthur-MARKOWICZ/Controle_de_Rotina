import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import { TarefasLoteBarra } from './TarefasLoteBarra'

const base = {
  quantidade: 2,
  visaoExcluidas: false,
  ocupado: false,
  projetos: [{ id: 'p1', nome: 'Casa', descricao: null, status: 'ATIVO' as const, createdAt: '', updatedAt: '' }],
  tags: [{ id: 'g1', nome: 'urgente', cor: '#000', createdAt: '', updatedAt: '' }],
  resultado: null,
  onPrazo: vi.fn(),
  onSemPrazo: vi.fn(),
  onProjeto: vi.fn(),
  onAdicionarTags: vi.fn(),
  onRemoverTags: vi.fn(),
  onConcluir: vi.fn(),
  onExcluir: vi.fn(),
  onRestaurar: vi.fn(),
  onLimpar: vi.fn(),
  onDispensarResultado: vi.fn(),
}

describe('TarefasLoteBarra', () => {
  it('não renderiza sem seleção', () => {
    const { container } = render(<TarefasLoteBarra {...base} quantidade={0} />)
    expect(container).toBeEmptyDOMElement()
  })

  it('mostra falhas mesmo depois de limpar a seleção', () => {
    render(
      <TarefasLoteBarra
        {...base}
        quantidade={0}
        resultado={{
          aplicadas: [],
          falhas: [{ id: 'b', titulo: 'B', motivo: 'Tarefa bloqueada' }],
          idsExcluidos: [],
          xpTotal: null,
        }}
      />,
    )
    expect(screen.getByText(/B: Tarefa bloqueada/)).toBeInTheDocument()
    expect(screen.queryByText(/0 selecionada/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Concluir' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Dispensar' })).toBeInTheDocument()
  })

  it('dispensa o resumo de falhas', async () => {
    const user = userEvent.setup()
    const onDispensarResultado = vi.fn()
    render(
      <TarefasLoteBarra
        {...base}
        quantidade={0}
        onDispensarResultado={onDispensarResultado}
        resultado={{
          aplicadas: [],
          falhas: [{ id: 'b', titulo: 'B', motivo: 'Tarefa bloqueada' }],
          idsExcluidos: [],
          xpTotal: null,
        }}
      />,
    )
    await user.click(screen.getByRole('button', { name: 'Dispensar' }))
    expect(onDispensarResultado).toHaveBeenCalled()
  })

  it('mostra a contagem e as ações da lista ativa', () => {
    render(<TarefasLoteBarra {...base} />)
    expect(screen.getByText('2 selecionadas')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Concluir' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Excluir' })).toBeInTheDocument()
  })

  it('na visão excluídas mostra só restaurar', () => {
    render(<TarefasLoteBarra {...base} visaoExcluidas />)
    expect(screen.getByRole('button', { name: 'Restaurar' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
  })

  it('dispara sem prazo', async () => {
    const user = userEvent.setup()
    const onSemPrazo = vi.fn()
    render(<TarefasLoteBarra {...base} onSemPrazo={onSemPrazo} />)
    await user.click(screen.getByRole('button', { name: 'Sem prazo' }))
    expect(onSemPrazo).toHaveBeenCalled()
  })

  it('escolhe sem projeto', async () => {
    const user = userEvent.setup()
    const onProjeto = vi.fn()
    render(<TarefasLoteBarra {...base} onProjeto={onProjeto} />)
    await user.selectOptions(screen.getByLabelText('Mudar projeto'), '__sem__')
    expect(onProjeto).toHaveBeenCalledWith(null)
  })

  it('lista falhas parciais', () => {
    render(
      <TarefasLoteBarra
        {...base}
        resultado={{
          aplicadas: [{ id: 'a', titulo: 'A' }],
          falhas: [{ id: 'b', titulo: 'B', motivo: 'Tarefa bloqueada' }],
          idsExcluidos: [],
          xpTotal: null,
        }}
      />,
    )
    expect(screen.getByText(/B: Tarefa bloqueada/)).toBeInTheDocument()
  })

  it('desabilita ações quando ocupado', () => {
    render(<TarefasLoteBarra {...base} ocupado />)
    expect(screen.getByRole('button', { name: 'Concluir' })).toBeDisabled()
  })

  it('escolhe um projeto da lista', async () => {
    const user = userEvent.setup()
    const onProjeto = vi.fn()
    render(<TarefasLoteBarra {...base} onProjeto={onProjeto} />)
    await user.selectOptions(screen.getByLabelText('Mudar projeto'), 'p1')
    expect(onProjeto).toHaveBeenCalledWith('p1')
  })

  it('adiciona e remove tag', async () => {
    const user = userEvent.setup()
    const onAdicionarTags = vi.fn()
    const onRemoverTags = vi.fn()
    render(<TarefasLoteBarra {...base} onAdicionarTags={onAdicionarTags} onRemoverTags={onRemoverTags} />)
    await user.selectOptions(screen.getByLabelText('Adicionar tags'), 'g1')
    await user.selectOptions(screen.getByLabelText('Remover tags'), 'g1')
    expect(onAdicionarTags).toHaveBeenCalledWith(['g1'])
    expect(onRemoverTags).toHaveBeenCalledWith(['g1'])
  })

  it('limpa a seleção e dispara prazo e concluir', async () => {
    const user = userEvent.setup()
    const onLimpar = vi.fn()
    const onPrazo = vi.fn()
    const onConcluir = vi.fn()
    render(<TarefasLoteBarra {...base} onLimpar={onLimpar} onPrazo={onPrazo} onConcluir={onConcluir} />)
    await user.click(screen.getByRole('button', { name: 'Limpar seleção' }))
    await user.click(screen.getByRole('button', { name: 'Mudar prazo' }))
    await user.click(screen.getByRole('button', { name: 'Concluir' }))
    expect(onLimpar).toHaveBeenCalled()
    expect(onPrazo).toHaveBeenCalled()
    expect(onConcluir).toHaveBeenCalled()
  })

  it('não chama onProjeto quando o select volta ao placeholder', async () => {
    const user = userEvent.setup()
    const onProjeto = vi.fn()
    render(<TarefasLoteBarra {...base} onProjeto={onProjeto} />)
    await user.selectOptions(screen.getByLabelText('Mudar projeto'), '')
    expect(onProjeto).not.toHaveBeenCalled()
  })

  it('mostra o singular com uma tarefa', () => {
    render(<TarefasLoteBarra {...base} quantidade={1} />)
    expect(screen.getByText('1 selecionada')).toBeInTheDocument()
  })

  it('dispara restaurar e excluir', async () => {
    const user = userEvent.setup()
    const onRestaurar = vi.fn()
    const onExcluir = vi.fn()
    const { rerender } = render(<TarefasLoteBarra {...base} visaoExcluidas onRestaurar={onRestaurar} />)
    await user.click(screen.getByRole('button', { name: 'Restaurar' }))
    expect(onRestaurar).toHaveBeenCalled()
    rerender(<TarefasLoteBarra {...base} onExcluir={onExcluir} />)
    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    expect(onExcluir).toHaveBeenCalled()
  })

  it('usa o id quando a falha não tem título', () => {
    render(
      <TarefasLoteBarra
        {...base}
        resultado={{
          aplicadas: [],
          falhas: [{ id: 'xyz', titulo: null, motivo: 'Tarefa não encontrada' }],
          idsExcluidos: [],
          xpTotal: null,
        }}
      />,
    )
    expect(screen.getByText(/xyz: Tarefa não encontrada/)).toBeInTheDocument()
  })
})
