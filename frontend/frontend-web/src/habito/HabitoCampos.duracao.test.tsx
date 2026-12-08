import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'

import { HabitoCampos } from './HabitoCampos'
import { HABITO_FORM_VAZIO, type HabitoFormErros, type HabitoFormValues } from './validation/habitoForm'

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
  erros = {},
}: {
  inicial?: HabitoFormValues
  erros?: HabitoFormErros
}) {
  const [values, setValues] = useState(inicial)
  return (
    <>
      <HabitoCampos
        values={values}
        onChange={setValues}
        tagIds={[]}
        onTagsChange={() => {}}
        objetivoIds={[]}
        onObjetivosChange={() => {}}
        erros={erros}
      />
      <output data-testid="duracao">{String(values.duracaoMinutos)}</output>
    </>
  )
}

const chip = (nome: string) => screen.getByRole('button', { name: nome })

describe('HabitoCampos: duração por chips', () => {
  it('chip 60 define 60 e mostra "1h"', async () => {
    const user = userEvent.setup()
    render(<Harness />)

    await user.click(chip('60'))

    expect(screen.getByTestId('duracao')).toHaveTextContent('60')
    expect(chip('60')).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByText('1h')).toBeInTheDocument()
  })

  it('editar 75 abre "Outro" com 75 e nenhum chip ativo', () => {
    render(<Harness inicial={{ ...HABITO_FORM_VAZIO, duracaoMinutos: 75 }} />)

    expect(screen.getByLabelText('Duração (minutos)')).toHaveValue(75)
    expect(chip('Outro')).toHaveAttribute('aria-pressed', 'true')
    expect(chip('60')).toHaveAttribute('aria-pressed', 'false')
    expect(screen.getByText('1h 15min')).toBeInTheDocument()
  })

  it('clicar num chip fecha "Outro"', async () => {
    const user = userEvent.setup()
    render(<Harness inicial={{ ...HABITO_FORM_VAZIO, duracaoMinutos: 75 }} />)

    await user.click(chip('45'))

    expect(screen.queryByLabelText('Duração (minutos)')).not.toBeInTheDocument()
    expect(screen.getByTestId('duracao')).toHaveTextContent('45')
    expect(chip('45')).toHaveAttribute('aria-pressed', 'true')
  })

  it('digitar 60 em "Outro" mantém "Outro" aberto', async () => {
    const user = userEvent.setup()
    render(<Harness />)

    await user.click(chip('Outro'))
    await user.clear(screen.getByLabelText('Duração (minutos)'))
    await user.type(screen.getByLabelText('Duração (minutos)'), '60')

    expect(screen.getByLabelText('Duração (minutos)')).toHaveValue(60)
    expect(chip('60')).toHaveAttribute('aria-pressed', 'false')
  })

  it('"Outro" = 20 não mostra total e exibe o erro de múltiplo', async () => {
    const user = userEvent.setup()
    render(<Harness erros={{ duracaoMinutos: 'A duração deve ser no mínimo 15 minutos e múltiplo de 15.' }} />)

    await user.click(chip('Outro'))
    await user.clear(screen.getByLabelText('Duração (minutos)'))
    await user.type(screen.getByLabelText('Duração (minutos)'), '20')

    expect(screen.getByLabelText('Duração (minutos)')).toHaveAccessibleDescription(/múltiplo de 15/)
    expect(screen.queryByText('20min')).not.toBeInTheDocument()
  })

  it('vazio mostra "Informe a duração em minutos." e esconde o total', async () => {
    const user = userEvent.setup()
    render(<Harness erros={{ duracaoMinutos: 'Informe a duração em minutos.' }} />)

    await user.click(chip('Outro'))
    await user.clear(screen.getByLabelText('Duração (minutos)'))

    expect(screen.getByText('Informe a duração em minutos.')).toBeInTheDocument()
    expect(screen.queryByText('30min')).not.toBeInTheDocument()
  })

  it('METRICA não mostra duração', () => {
    render(<Harness inicial={{ ...HABITO_FORM_VAZIO, tipo: 'METRICA' }} />)

    expect(screen.queryByRole('button', { name: 'Outro' })).not.toBeInTheDocument()
    expect(screen.queryByText('Duração')).not.toBeInTheDocument()
  })

  it('Enter e Espaço no chip acionam e mudam aria-pressed', async () => {
    const user = userEvent.setup()
    render(<Harness />)

    chip('90').focus()
    await user.keyboard('{Enter}')
    expect(chip('90')).toHaveAttribute('aria-pressed', 'true')

    chip('15').focus()
    await user.keyboard(' ')
    expect(chip('15')).toHaveAttribute('aria-pressed', 'true')
    expect(chip('90')).toHaveAttribute('aria-pressed', 'false')
    expect(screen.getByTestId('duracao')).toHaveTextContent('15')
  })

  it('com "Outro" aberto só o campo numérico leva o id e o erro de duração', () => {
    const { container } = render(
      <Harness
        inicial={{ ...HABITO_FORM_VAZIO, duracaoMinutos: 20 }}
        erros={{ duracaoMinutos: 'A duração deve ser no mínimo 15 minutos e múltiplo de 15.' }}
      />,
    )

    const alvos = container.querySelectorAll('#habito-duracao')
    expect(alvos).toHaveLength(1)
    expect(alvos[0].tagName).toBe('INPUT')
    expect(container.querySelectorAll('[aria-invalid="true"]')).toHaveLength(1)
  })

  it('com "Outro" fechado só o primeiro chip leva o id e o erro de duração', () => {
    const { container } = render(
      <Harness erros={{ duracaoMinutos: 'Informe a duração em minutos.' }} />,
    )

    const alvos = container.querySelectorAll('#habito-duracao')
    expect(alvos).toHaveLength(1)
    expect(alvos[0]).toHaveTextContent('15')
    expect(alvos[0]).toHaveAttribute('aria-invalid', 'true')
  })
})
