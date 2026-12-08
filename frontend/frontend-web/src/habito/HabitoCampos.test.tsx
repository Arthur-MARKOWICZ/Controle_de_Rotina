import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'

import { HABITO_FORM_VAZIO, type HabitoFormValues } from './validation/habitoForm'
import { HabitoCampos } from './HabitoCampos'

vi.mock('../objetivo/api/objetivoApi', () => ({
  listarObjetivos: vi.fn().mockResolvedValue({
    content: [],
    page: { size: 100, number: 0, totalElements: 0, totalPages: 0 },
  }),
}))

vi.mock('../tag/api/tagApi', () => ({
  listarTags: vi.fn().mockResolvedValue([]),
  criarTag: vi.fn(),
  TAG_COR_PADRAO: '#6B7280',
}))

function Harness({
  inicial = HABITO_FORM_VAZIO,
  desabilitado = false,
}: {
  inicial?: HabitoFormValues
  desabilitado?: boolean
}) {
  const [values, setValues] = useState(inicial)
  return (
    <>
      <HabitoCampos
        values={values}
        onChange={setValues}
        desabilitado={desabilitado}
        tagIds={[]}
        onTagsChange={() => undefined}
        objetivoIds={[]}
        onObjetivosChange={() => undefined}
      />
      <output data-testid="titulo">{values.titulo}</output>
      <output data-testid="dias">{values.diasSemana.join(',')}</output>
      <output data-testid="horario">{values.horarioPreferencial}</output>
      <output data-testid="lembretes">{values.lembretesMinutosAntes.join(',')}</output>
    </>
  )
}

describe('HabitoCampos', () => {
  it('atualiza o título digitado', async () => {
    const user = userEvent.setup()
    render(<Harness />)

    await user.type(screen.getByLabelText('Título'), 'Meditar')

    expect(screen.getByTestId('titulo')).toHaveTextContent('Meditar')
  })

  it('alterna um dia da semana sem perder os demais', async () => {
    const user = userEvent.setup()
    render(<Harness inicial={{ ...HABITO_FORM_VAZIO, diasSemana: ['SEGUNDA'] }} />)

    await user.click(screen.getByRole('checkbox', { name: /quarta/i }))
    expect(screen.getByTestId('dias')).toHaveTextContent('SEGUNDA,QUARTA')

    await user.click(screen.getByRole('checkbox', { name: /segunda/i }))
    expect(screen.getByTestId('dias')).toHaveTextContent('QUARTA')
  })

  it('aceita duração vazia enquanto o usuário apaga o campo', async () => {
    const user = userEvent.setup()
    render(<Harness />)

    await user.click(screen.getByRole('button', { name: 'Outro' }))
    await user.clear(screen.getByLabelText('Duração (minutos)'))

    expect(screen.getByLabelText('Duração (minutos)')).toHaveValue(null)
  })

  it('não altera valores quando desabilitado (hábito excluído)', async () => {
    const user = userEvent.setup()
    render(
      <Harness
        inicial={{ ...HABITO_FORM_VAZIO, titulo: 'Correr', diasSemana: ['SEGUNDA'] }}
        desabilitado
      />,
    )

    expect(screen.getByLabelText('Título')).toBeDisabled()
    expect(screen.getByRole('button', { name: '30' })).toBeDisabled()
    await user.click(screen.getByRole('checkbox', { name: /terça/i }))
    expect(screen.getByTestId('dias')).toHaveTextContent('SEGUNDA')
  })

  it('mostra e limpa o horário preferencial', async () => {
    const user = userEvent.setup()
    render(<Harness inicial={{ ...HABITO_FORM_VAZIO, horarioPreferencial: '07:00' }} />)

    expect(screen.getByLabelText(/horário preferencial/i)).toHaveValue('07:00')
    await user.click(screen.getByRole('button', { name: /limpar horário/i }))
    expect(screen.getByTestId('horario')).toHaveTextContent('')
    expect(screen.queryByRole('button', { name: /limpar horário/i })).not.toBeInTheDocument()
  })

  it('não renderiza limpar horário quando o campo está vazio', () => {
    render(<Harness />)

    expect(screen.queryByRole('button', { name: /limpar horário/i })).not.toBeInTheDocument()
  })

  it('propaga descrição opcional', async () => {
    const user = userEvent.setup()
    render(<Harness />)

    await user.type(screen.getByLabelText(/descrição/i), 'Manhã')

    expect(screen.getByLabelText(/descrição/i)).toHaveValue('Manhã')
  })

  describe('atalhos de dias', () => {
    const atalho = (nome: RegExp) => screen.getByRole('button', { name: nome })

    it('"Todos os dias" marca os 7 dias e fica ativo', async () => {
      const user = userEvent.setup()
      render(<Harness />)

      await user.click(atalho(/todos os dias/i))

      expect(screen.getByTestId('dias').textContent?.split(',')).toHaveLength(7)
      expect(atalho(/todos os dias/i)).toHaveAttribute('aria-pressed', 'true')
    })

    it('substitui em vez de somar e repetir o clique mantém', async () => {
      const user = userEvent.setup()
      render(<Harness />)

      await user.click(atalho(/fins de semana/i))
      expect(screen.getByTestId('dias')).toHaveTextContent('SABADO,DOMINGO')
      await user.click(atalho(/dias úteis/i))
      expect(screen.getByTestId('dias')).toHaveTextContent('SEGUNDA,TERCA,QUARTA,QUINTA,SEXTA')
      await user.click(atalho(/dias úteis/i))
      expect(screen.getByTestId('dias')).toHaveTextContent('SEGUNDA,TERCA,QUARTA,QUINTA,SEXTA')
      expect(atalho(/fins de semana/i)).toHaveAttribute('aria-pressed', 'false')
    })

    it('desmarcar um chip desativa o atalho e marcar à mão o conjunto o ativa', async () => {
      const user = userEvent.setup()
      render(<Harness />)

      await user.click(atalho(/todos os dias/i))
      await user.click(screen.getByRole('checkbox', { name: /sábado/i }))
      await user.click(screen.getByRole('checkbox', { name: /domingo/i }))

      expect(atalho(/todos os dias/i)).toHaveAttribute('aria-pressed', 'false')
      expect(atalho(/dias úteis/i)).toHaveAttribute('aria-pressed', 'true')
    })

    it('Limpar zera os dias e nenhum atalho fica ativo', async () => {
      const user = userEvent.setup()
      render(<Harness inicial={{ ...HABITO_FORM_VAZIO, diasSemana: ['SABADO', 'DOMINGO'] }} />)

      await user.click(screen.getByRole('button', { name: /^limpar$/i }))

      expect(screen.getByTestId('dias')).toHaveTextContent('')
      expect(atalho(/fins de semana/i)).toHaveAttribute('aria-pressed', 'false')
    })

    it('começa sem atalho ativo no formulário novo', () => {
      render(<Harness />)

      expect(atalho(/todos os dias/i)).toHaveAttribute('aria-pressed', 'false')
    })

    it('desabilitado: atalhos e Limpar bloqueados e dias intactos', async () => {
      const user = userEvent.setup()
      render(<Harness inicial={{ ...HABITO_FORM_VAZIO, diasSemana: ['SEGUNDA'] }} desabilitado />)

      expect(atalho(/todos os dias/i)).toBeDisabled()
      expect(screen.getByRole('button', { name: /^limpar$/i })).toBeDisabled()
      await user.click(atalho(/todos os dias/i))
      expect(screen.getByTestId('dias')).toHaveTextContent('SEGUNDA')
    })
  })
})

describe('HabitoCampos: Avisar no celular', () => {
  const com7h = { ...HABITO_FORM_VAZIO, horarioPreferencial: '07:00' }
  const interruptor = () => screen.getByRole('switch', { name: 'Avisar no celular' })

  it('ligar o interruptor marca "Na hora" e mostra a hora de cada aviso', async () => {
    const user = userEvent.setup()
    render(<Harness inicial={com7h} />)

    await user.click(interruptor())

    expect(screen.getByTestId('lembretes')).toHaveTextContent(/^0$/)
    expect(screen.getByRole('checkbox', { name: /na hora/i })).toBeChecked()
    expect(screen.getByText('06:55')).toBeInTheDocument()
    expect(screen.getByText('06:50')).toBeInTheDocument()
  })

  it('desligar o interruptor desmarca todos', async () => {
    const user = userEvent.setup()
    render(<Harness inicial={{ ...com7h, lembretesMinutosAntes: [0, 10] }} />)

    await user.click(interruptor())

    expect(screen.getByTestId('lembretes')).toBeEmptyDOMElement()
    expect(screen.getByRole('checkbox', { name: /10 min antes/i })).not.toBeChecked()
  })

  it('desmarcar o último lembrete desliga o interruptor', async () => {
    const user = userEvent.setup()
    render(<Harness inicial={{ ...com7h, lembretesMinutosAntes: [5] }} />)
    expect(interruptor()).toBeChecked()

    await user.click(screen.getByRole('checkbox', { name: /5 min antes/i }))

    expect(interruptor()).not.toBeChecked()
  })

  it('sem horário o bloco fica desabilitado com a explicação', () => {
    render(<Harness />)

    expect(interruptor()).toBeDisabled()
    expect(screen.getByText(/defina um horário preferencial para ativar/i)).toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: /na hora/i })).not.toBeInTheDocument()
  })

  it('definir o horário habilita o bloco sem marcar nada', async () => {
    const user = userEvent.setup()
    render(<Harness />)

    await user.type(screen.getByLabelText(/horário preferencial/i), '07:00')

    expect(interruptor()).toBeEnabled()
    expect(interruptor()).not.toBeChecked()
    expect(screen.getByTestId('lembretes')).toBeEmptyDOMElement()
  })

  it('limpar o horário com lembretes zera a lista e mostra o aviso', async () => {
    const user = userEvent.setup()
    render(<Harness inicial={{ ...com7h, lembretesMinutosAntes: [0, 5] }} />)

    await user.click(screen.getByRole('button', { name: /limpar horário/i }))

    expect(screen.getByTestId('lembretes')).toBeEmptyDOMElement()
    expect(screen.getByText(/lembretes foram removidos/i)).toHaveAttribute('role', 'status')
    expect(interruptor()).toBeDisabled()
  })

  it('limpar o horário sem lembretes não mostra aviso', async () => {
    const user = userEvent.setup()
    render(<Harness inicial={com7h} />)

    await user.click(screen.getByRole('button', { name: /limpar horário/i }))

    expect(screen.queryByText(/lembretes foram removidos/i)).not.toBeInTheDocument()
  })

  it('horário às 00:05 mostra o aviso de 10 min no dia anterior', () => {
    render(<Harness inicial={{ ...com7h, horarioPreferencial: '00:05' }} />)

    expect(screen.getByText('23:55 (dia anterior)')).toBeInTheDocument()
  })

  it('formulário desabilitado trava o interruptor mesmo com horário', () => {
    render(<Harness inicial={com7h} desabilitado />)

    expect(interruptor()).toBeDisabled()
  })
})
