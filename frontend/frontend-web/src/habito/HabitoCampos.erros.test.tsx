import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'

import { HabitoCampos } from './HabitoCampos'
import {
  HABITO_FORM_VAZIO,
  type HabitoFormErros,
  type HabitoFormValues,
} from './validation/habitoForm'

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
  errosIniciais = {},
  inicial = HABITO_FORM_VAZIO,
}: {
  errosIniciais?: HabitoFormErros
  inicial?: HabitoFormValues
}) {
  const [values, setValues] = useState(inicial)
  const [erros, setErros] = useState(errosIniciais)
  return (
    <HabitoCampos
      values={values}
      onChange={setValues}
      erros={erros}
      onErroLimpo={(campo) =>
        setErros((e) => {
          const { [campo]: _x, ...resto } = e
          return resto
        })
      }
      tagIds={[]}
      onTagsChange={() => undefined}
      objetivoIds={[]}
      onObjetivosChange={() => undefined}
    />
  )
}

const TODOS: HabitoFormErros = {
  titulo: 'Informe o título.',
  duracaoMinutos: 'A duração deve ser no mínimo 15 minutos e múltiplo de 15.',
  diasSemana: 'Selecione pelo menos um dia da semana. Use os atalhos ou os dias.',
}

describe('HabitoCampos com erros por campo', () => {
  it('sem erros não mostra mensagem nem aria-invalid', () => {
    render(<Harness />)

    expect(screen.queryByText(/informe o título/i)).not.toBeInTheDocument()
    expect(document.querySelector('[aria-invalid]')).toBeNull()
  })

  it('mostra a mensagem de cada campo inválido', () => {
    render(<Harness errosIniciais={TODOS} />)

    expect(screen.getByText('Informe o título.')).toBeInTheDocument()
    expect(screen.getByText(/múltiplo de 15\.$/)).toBeInTheDocument()
    expect(screen.getByText(/^Selecione pelo menos um dia/)).toBeInTheDocument()
  })

  it('liga o campo à mensagem com aria-invalid e aria-describedby', () => {
    render(<Harness errosIniciais={TODOS} />)

    const titulo = screen.getByLabelText('Título')
    expect(titulo).toHaveAttribute('aria-invalid', 'true')
    expect(titulo).toHaveAccessibleDescription('Informe o título.')
    expect(screen.getByRole('button', { name: '15' })).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText(/horário preferencial/i)).not.toHaveAttribute('aria-invalid')
  })

  it('mensagem de campo não usa role alert (o resumo anuncia)', () => {
    render(<Harness errosIniciais={TODOS} />)

    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('corrigir um campo limpa só o erro dele', async () => {
    const user = userEvent.setup()
    render(<Harness errosIniciais={TODOS} />)

    await user.type(screen.getByLabelText('Título'), 'a')

    expect(screen.queryByText('Informe o título.')).not.toBeInTheDocument()
    expect(screen.getByLabelText('Título')).not.toHaveAttribute('aria-invalid')
    expect(screen.getByText(/múltiplo de 15\.$/)).toBeInTheDocument()
  })

  it('dias: mensagem junto do campo, no fieldset e no primeiro atalho', () => {
    render(<Harness errosIniciais={TODOS} />)

    const atalho = screen.getByRole('button', { name: /todos os dias/i })
    expect(atalho).toHaveAttribute('id', 'habito-dias-atalho')
    expect(atalho).toHaveAttribute('aria-describedby', 'habito-dias-erro')
    expect(document.querySelector('fieldset.habito-dias')).toHaveAttribute('aria-invalid', 'true')
  })

  it('atalho de dias limpa o erro de dias', async () => {
    const user = userEvent.setup()
    render(<Harness errosIniciais={TODOS} />)

    await user.click(screen.getByRole('button', { name: /dias úteis/i }))

    expect(screen.queryByText(/^Selecione pelo menos um dia/)).not.toBeInTheDocument()
    expect(screen.getByText('Informe o título.')).toBeInTheDocument()
  })

  it('marcar um dia limpa o erro de dias', async () => {
    const user = userEvent.setup()
    render(<Harness errosIniciais={TODOS} />)

    await user.click(screen.getByRole('checkbox', { name: /segunda/i }))

    expect(screen.queryByText(/^Selecione pelo menos um dia/)).not.toBeInTheDocument()
  })

  it('METRICA mostra erros de unidade e meta no lugar da duração', () => {
    render(
      <Harness
        inicial={{ ...HABITO_FORM_VAZIO, tipo: 'METRICA' }}
        errosIniciais={{ unidade: 'Informe a unidade (ex.: páginas).', metaDiaria: 'Informe uma meta entre 1 e 100000.' }}
      />,
    )

    expect(screen.getByLabelText('Unidade')).toHaveAccessibleDescription('Informe a unidade (ex.: páginas).')
    expect(screen.getByLabelText('Meta diária')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.queryByLabelText('Duração (minutos)')).not.toBeInTheDocument()
  })

  it('trocar o tipo limpa os erros dos campos do tipo anterior', async () => {
    const user = userEvent.setup()
    render(<Harness errosIniciais={TODOS} />)

    await user.click(screen.getByRole('radio', { name: /por quantidade/i }))

    expect(screen.getByText('Informe o título.')).toBeInTheDocument()
    expect(screen.queryByText(/múltiplo de 15\.$/)).not.toBeInTheDocument()
  })
})
