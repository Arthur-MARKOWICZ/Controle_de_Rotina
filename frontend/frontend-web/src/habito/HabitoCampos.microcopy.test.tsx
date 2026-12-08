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

const HINT_TIPO = 'Depois de criado, não dá para trocar entre tempo e quantidade.'
const HINT_META = 'Quanto você quer alcançar por dia (1 a 100.000).'
const HINT_HORARIO = 'Usado como sugestão no plano e para lembretes no celular.'

function Harness({
  inicial = HABITO_FORM_VAZIO,
  tipoFixo = false,
}: {
  inicial?: HabitoFormValues
  tipoFixo?: boolean
}) {
  const [values, setValues] = useState(inicial)
  return (
    <HabitoCampos
      values={values}
      onChange={setValues}
      desabilitado={false}
      tipoFixo={tipoFixo}
      tagIds={[]}
      onTagsChange={() => undefined}
      objetivoIds={[]}
      onObjetivosChange={() => undefined}
    />
  )
}

describe('HabitoCampos — microcopy', () => {
  it('mostraHintDeTipoDefinitivoNaCriacao', () => {
    render(<Harness />)
    expect(screen.getByText(HINT_TIPO)).toBeInTheDocument()
  })

  it('mantemHintDeTipoDefinitivoAoTrocarParaQuantidade', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    await user.click(screen.getByLabelText('Por quantidade'))
    expect(screen.getByText(HINT_TIPO)).toBeInTheDocument()
  })

  it('naoMostraHintDeTipoEmEdicaoEMantemTextoDeTipoFixo', () => {
    render(<Harness tipoFixo inicial={{ ...HABITO_FORM_VAZIO, tipo: 'TEMPO' }} />)
    expect(screen.queryByText(HINT_TIPO)).not.toBeInTheDocument()
    expect(screen.getByText(/por tempo \(não pode ser alterado\)/i)).toBeInTheDocument()
  })

  it('mostraHintDeMetaNovoSoParaQuantidade', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    expect(screen.queryByText(HINT_META)).not.toBeInTheDocument()
    await user.click(screen.getByLabelText('Por quantidade'))
    expect(screen.getByText(HINT_META)).toBeInTheDocument()
    expect(screen.queryByText(/Quanto fechar o dia/)).not.toBeInTheDocument()
  })

  it('mostraHintDeHorarioAlinhadoAosLembretes', () => {
    render(<Harness />)
    expect(screen.getByText(HINT_HORARIO)).toBeInTheDocument()
    expect(screen.queryByText(/avisa nesses momentos/)).not.toBeInTheDocument()
  })

  it('mostraHintDeHorarioTambemEmEdicao', () => {
    render(<Harness tipoFixo />)
    expect(screen.getByText(HINT_HORARIO)).toBeInTheDocument()
  })

  it('naoDuplicaHintsDeTextoAoRerenderizar', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    await user.click(screen.getByLabelText('Por quantidade'))
    await user.click(screen.getByLabelText('Por tempo'))
    expect(screen.getAllByText(HINT_TIPO)).toHaveLength(1)
    expect(screen.getAllByText(HINT_HORARIO)).toHaveLength(1)
  })
})
