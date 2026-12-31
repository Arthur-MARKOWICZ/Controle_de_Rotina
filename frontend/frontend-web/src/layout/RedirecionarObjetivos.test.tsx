import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation, useNavigate, type InitialEntry } from 'react-router-dom'
import { describe, expect, it } from 'vitest'

import { RedirecionarObjetivos } from './RedirecionarObjetivos'

function Destino() {
  const { pathname, search, hash, state } = useLocation()
  const navigate = useNavigate()
  return (
    <>
      <p data-testid="destino">{`${pathname}${search}${hash}`}</p>
      <p data-testid="state">{JSON.stringify(state)}</p>
      <button type="button" onClick={() => navigate(-1)}>
        Voltar
      </button>
    </>
  )
}

function abrir(...entries: InitialEntry[]) {
  render(
    <MemoryRouter initialEntries={entries} initialIndex={entries.length - 1}>
      <Routes>
        <Route path="/objetivos/*" element={<RedirecionarObjetivos />} />
        <Route path="*" element={<Destino />} />
      </Routes>
    </MemoryRouter>,
  )
}

const destino = () => screen.getByTestId('destino')

describe('RedirecionarObjetivos', () => {
  it.each([
    ['/objetivos', '/metas'],
    ['/objetivos/nova', '/metas/nova'],
    ['/objetivos/abc', '/metas/abc'],
    ['/objetivos/abc/editar', '/metas/abc/editar'],
  ])('leva %s para %s', (antigo, novo) => {
    abrir(antigo)

    expect(destino()).toHaveTextContent(new RegExp(`^${novo}$`))
  })

  it.each([
    ['/objetivos?visao=encerrados&page=1', '/metas?visao=encerrados&page=1'],
    ['/objetivos?status=CONCLUIDO', '/metas?status=CONCLUIDO'],
    ['/objetivos/abc#itens', '/metas/abc#itens'],
  ])('mantém query e hash de %s', (antigo, novo) => {
    abrir(antigo)

    expect(destino().textContent).toBe(novo)
  })

  it('troca só o prefixo, sem mexer em "objetivos" no resto do endereço', () => {
    abrir('/objetivos/objetivos?origem=/objetivos')

    expect(destino().textContent).toBe('/metas/objetivos?origem=/objetivos')
  })

  it.each([
    ['/Objetivos', '/metas'],
    ['/OBJETIVOS/abc', '/metas/abc'],
  ])('redireciona o link antigo com maiúsculas %s', (antigo, novo) => {
    abrir(antigo)

    expect(destino().textContent).toBe(novo)
  })

  it('preserva o state da navegação', () => {
    abrir({ pathname: '/objetivos/abc', state: { listaSearch: '?page=2' } })

    expect(screen.getByTestId('state')).toHaveTextContent('{"listaSearch":"?page=2"}')
  })

  it('substitui o endereço antigo no histórico: Voltar retorna à página anterior, sem laço', async () => {
    abrir('/tarefas', '/objetivos')
    expect(destino().textContent).toBe('/metas')

    await userEvent.click(screen.getByRole('button', { name: 'Voltar' }))

    expect(destino().textContent).toBe('/tarefas')
  })
})
