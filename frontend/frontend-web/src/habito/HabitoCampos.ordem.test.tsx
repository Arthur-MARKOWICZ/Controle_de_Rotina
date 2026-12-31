import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'

import { HabitoCampos } from './HabitoCampos'
import { HABITO_FORM_VAZIO, type HabitoFormValues } from './validation/habitoForm'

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
  tagIds = [],
  objetivoIds = [],
  tipoFixo = false,
}: {
  inicial?: HabitoFormValues
  tagIds?: string[]
  objetivoIds?: string[]
  tipoFixo?: boolean
}) {
  const [values, setValues] = useState(inicial)
  return (
    <HabitoCampos
      values={values}
      onChange={setValues}
      tagIds={tagIds}
      onTagsChange={() => undefined}
      objetivoIds={objetivoIds}
      onObjetivosChange={() => undefined}
      tipoFixo={tipoFixo}
    />
  )
}

/** Primeiro controle da Duração (id estável, independe do widget). */
const duracao = () => document.getElementById('habito-duracao')!

const organizacao = () => screen.getByText('Organização (opcional)').closest('details')!

/** `a` vem antes de `b` no DOM. */
function antes(a: HTMLElement, b: HTMLElement) {
  return Boolean(a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING)
}

describe('HabitoCampos: ordem e Organização', () => {
  it('Título vem antes de Como medir, Duração, Dias, Horário e Organização', () => {
    render(<Harness />)
    const ordem = [
      screen.getByLabelText('Título'),
      screen.getByRole('group', { name: 'Como medir' }),
      duracao(),
      screen.getByText('Dias da semana', { selector: 'legend' }),
      screen.getByLabelText(/horário preferencial/i),
      screen.getByRole('group', { name: 'Avisar no celular' }),
      organizacao(),
    ]
    for (let i = 0; i < ordem.length - 1; i++) {
      expect(antes(ordem[i], ordem[i + 1])).toBe(true)
    }
  })

  it('tipo quantidade mantém Unidade e Alvo diário logo após Como medir, antes de Dias', () => {
    render(<Harness inicial={{ ...HABITO_FORM_VAZIO, tipo: 'METRICA' }} />)
    const tipo = screen.getByRole('group', { name: 'Como medir' })
    const unidade = screen.getByLabelText('Unidade')
    const meta = screen.getByLabelText('Alvo diário')
    const dias = screen.getByText('Dias da semana', { selector: 'legend' })
    expect(antes(tipo, unidade) && antes(unidade, meta) && antes(meta, dias)).toBe(true)
  })

  it('Tab a partir do Título passa por Como medir, Duração, atalhos de dias, Horário e lembretes, nessa ordem', async () => {
    const user = userEvent.setup()
    render(<Harness inicial={{ ...HABITO_FORM_VAZIO, horarioPreferencial: '07:00', lembretesMinutosAntes: [0] }} />)
    screen.getByLabelText('Título').focus()

    const visitados: Element[] = []
    for (let i = 0; i < 40; i++) {
      await user.tab()
      visitados.push(document.activeElement!)
    }
    const pos = (el: HTMLElement) => visitados.indexOf(el)
    const atalho = screen.getByRole('button', { name: /todos os dias/i })
    const horario = screen.getByLabelText(/horário preferencial/i)
    const tipo = screen.getByRole('radio', { name: 'Por tempo' })
    expect(pos(tipo)).toBeGreaterThan(-1)
    expect(pos(tipo)).toBeLessThan(pos(duracao()))
    expect(pos(duracao())).toBeLessThan(pos(atalho))
    expect(pos(atalho)).toBeLessThan(pos(horario))
    expect(pos(horario)).toBeLessThan(pos(screen.getByRole('switch', { name: 'Avisar no celular' })))
  })

  it('tipo fixo (edição) não mostra Como medir e mantém Título antes da Duração', () => {
    render(<Harness tipoFixo />)
    expect(screen.queryByRole('group', { name: 'Como medir' })).not.toBeInTheDocument()
    expect(antes(screen.getByLabelText('Título'), duracao())).toBe(true)
  })

  it('criar: Organização recolhida e sem foco forçado em edição', () => {
    render(<Harness />)
    expect(organizacao()).not.toHaveAttribute('open')
    expect(screen.getByLabelText('Título')).toHaveFocus()
  })

  it('editar com tag, objetivo ou descrição abre a seção', () => {
    const { unmount } = render(<Harness tagIds={['t1']} />)
    expect(organizacao()).toHaveAttribute('open')
    unmount()
    const r2 = render(<Harness objetivoIds={['o1']} />)
    expect(organizacao()).toHaveAttribute('open')
    r2.unmount()
    render(<Harness inicial={{ ...HABITO_FORM_VAZIO, descricao: 'Algo' }} />)
    expect(organizacao()).toHaveAttribute('open')
  })

  it('editar sem valores mantém a seção recolhida', () => {
    render(<Harness tipoFixo inicial={{ ...HABITO_FORM_VAZIO, titulo: 'X' }} />)
    expect(organizacao()).not.toHaveAttribute('open')
  })

  it('recolher e abrir de novo não perde a descrição', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    await user.click(screen.getByText('Organização (opcional)'))
    await user.type(screen.getByLabelText(/descrição/i), 'Minha nota')

    await user.click(screen.getByText('Organização (opcional)'))
    expect(organizacao()).not.toHaveAttribute('open')
    await user.click(screen.getByText('Organização (opcional)'))

    expect(screen.getByLabelText(/descrição/i)).toHaveValue('Minha nota')
  })
})
