import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

import { BlocoCard } from './BlocoCard'

describe('BlocoCard (T2)', () => {
  it('exibe prioridade e status em português, não enum cru', () => {
    render(
      <MemoryRouter>
        <BlocoCard
          ordem={1}
          titulo="Estudar Spring"
          tarefaId="t-1"
          duracaoMinutos={60}
          prioridade="ALTA"
          statusExecucao="EM_ANDAMENTO"
        />
      </MemoryRouter>,
    )

    expect(screen.getByText('Estudar Spring')).toBeInTheDocument()
    expect(screen.getByText('Alta')).toBeInTheDocument()
    expect(screen.getByText('Em andamento')).toBeInTheDocument()
    expect(screen.queryByText('ALTA')).not.toBeInTheDocument()
    expect(screen.queryByText('EM_ANDAMENTO')).not.toBeInTheDocument()
  })

  it('em rascunho mostra ação Remover quando onRemover é passado', async () => {
    const onRemover = vi.fn()
    const { default: userEvent } = await import('@testing-library/user-event')
    const user = userEvent.setup()

    render(
      <MemoryRouter>
        <BlocoCard
          ordem={1}
          titulo="Estudar Spring"
          tarefaId="t-1"
          duracaoMinutos={60}
          prioridade="MEDIA"
          onRemover={onRemover}
        />
      </MemoryRouter>,
    )

    expect(screen.getByText('Média')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /remover estudar spring/i }))
    expect(onRemover).toHaveBeenCalledOnce()
  })

  it('mostra o motivo registrado em relação à data do plano', () => {
    render(
      <MemoryRouter>
        <BlocoCard
          ordem={1}
          titulo="Estudar Spring"
          tarefaId="t-1"
          duracaoMinutos={60}
          dataPlano="2026-10-20"
          motivo={{
            origem: 'PRIORIDADE',
            prioridade: 'ALTA',
            prazo: '2026-10-22',
            atrasada: false,
            saldoMinutos: 120,
          }}
        />
      </MemoryRouter>,
    )

    expect(
      screen.getByText('Prazo 2 dias depois deste dia · prioridade alta · restavam 2h a planejar'),
    ).toBeInTheDocument()
  })

  it('bloco sem motivo diz que não foi registrado, sem inventar pelos dados atuais', () => {
    render(
      <MemoryRouter>
        <BlocoCard
          ordem={1}
          titulo="Estudar Spring"
          tarefaId="t-1"
          duracaoMinutos={60}
          prioridade="ALTA"
          dataPlano="2026-10-20"
          motivo={null}
        />
      </MemoryRouter>,
    )

    expect(screen.getByText('Motivo não registrado')).toBeInTheDocument()
    expect(screen.queryByText(/prazo/i)).not.toBeInTheDocument()
  })

  it('T5: card do bloco exibe nome do projeto quando presente', () => {
    render(
      <MemoryRouter>
        <BlocoCard
          ordem={1}
          titulo="Estudar Spring"
          tarefaId="t-1"
          duracaoMinutos={60}
          prioridade="ALTA"
          projetoNome="TCC"
        />
      </MemoryRouter>,
    )

    expect(screen.getByText('TCC')).toBeInTheDocument()
    expect(document.querySelector('.badge--projeto')).toHaveTextContent('TCC')
  })

  it('T5: sem projetoNome não mostra chip de projeto', () => {
    render(
      <MemoryRouter>
        <BlocoCard
          ordem={1}
          titulo="Estudar Spring"
          tarefaId="t-1"
          duracaoMinutos={60}
          prioridade="ALTA"
        />
      </MemoryRouter>,
    )

    expect(document.querySelector('.badge--projeto')).not.toBeInTheDocument()
  })

  it('bloco de tarefa bloqueada indica a espera e não recebe ações de sessão', () => {
    render(
      <MemoryRouter>
        <BlocoCard
          ordem={1}
          titulo="Estudar Spring"
          tarefaId="t-1"
          duracaoMinutos={60}
          prioridade="ALTA"
          statusExecucao="NAO_INICIADO"
          espera="Espera Revisar API"
          acoes={null}
        />
      </MemoryRouter>,
    )

    expect(screen.getByText('Espera Revisar API')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /iniciar/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /concluir/i })).not.toBeInTheDocument()
  })

  it('bloco sem espera não mostra indicação de bloqueio', () => {
    render(
      <MemoryRouter>
        <BlocoCard
          ordem={1}
          titulo="Estudar Spring"
          tarefaId="t-1"
          duracaoMinutos={60}
          prioridade="ALTA"
          statusExecucao="NAO_INICIADO"
        />
      </MemoryRouter>,
    )

    expect(screen.queryByText(/espera/i)).not.toBeInTheDocument()
  })

  it('pinta a estação com a cor de linha do projeto', () => {
    const { container } = render(
      <MemoryRouter>
        <BlocoCard ordem={1} titulo="Revisar" tarefaId="t-1" duracaoMinutos={60} projetoNome="TCC" />
      </MemoryRouter>,
    )

    expect(container.querySelector('li')?.style.getPropertyValue('--linha-cor')).toMatch(/^var\(--linha-[1-4]\)$/)
  })

  it('usa a linha cinza de hábito para bloco de hábito', () => {
    const { container } = render(
      <MemoryRouter>
        <BlocoCard ordem={2} titulo="Leitura" origem="HABITO" habitoId="h-1" duracaoMinutos={30} />
      </MemoryRouter>,
    )

    expect(container.querySelector('li')?.style.getPropertyValue('--linha-cor')).toBe('var(--linha-habito)')
  })
})
