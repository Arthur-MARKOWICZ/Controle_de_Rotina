import { describe, expect, it } from 'vitest'

import { rotuloPorRota, tituloPorRota } from './documentTitle'

describe('tituloPorRota (T4)', () => {
  it('define títulos esperados para rotas protegidas e auth', () => {
    expect(tituloPorRota('/confirmar-email')).toBe('Confirmar e-mail · Controle de Rotina')
    expect(tituloPorRota('/plano')).toBe('Plano · Controle de Rotina')
    expect(tituloPorRota('/tarefas')).toBe('Tarefas · Controle de Rotina')
    expect(tituloPorRota('/tarefas/nova')).toBe('Nova tarefa · Controle de Rotina')
    expect(tituloPorRota('/tarefas/abc-123')).toBe('Editar tarefa · Controle de Rotina')
    expect(tituloPorRota('/projetos')).toBe('Projetos · Controle de Rotina')
    expect(tituloPorRota('/projetos/nova')).toBe('Novo projeto · Controle de Rotina')
    expect(tituloPorRota('/projetos/abc-123')).toBe('Projeto · Controle de Rotina')
    expect(tituloPorRota('/metas')).toBe('Metas · Controle de Rotina')
    expect(tituloPorRota('/metas/nova')).toBe('Nova meta · Controle de Rotina')
    expect(tituloPorRota('/metas/abc-123')).toBe('Meta · Controle de Rotina')
    expect(tituloPorRota('/metas/planejar')).toBe('Planejar o ano · Controle de Rotina')
    expect(tituloPorRota('/metas/abc-123/editar')).toBe(
      'Editar meta · Controle de Rotina',
    )
    expect(tituloPorRota('/habitos')).toBe('Hábitos · Controle de Rotina')
    expect(tituloPorRota('/habitos/nova')).toBe('Novo hábito · Controle de Rotina')
    expect(tituloPorRota('/habitos/historico')).toBe('Histórico dos hábitos · Controle de Rotina')
    expect(tituloPorRota('/habitos/abc-123')).toBe('Hábito · Controle de Rotina')
    expect(tituloPorRota('/calendario')).toBe('Calendário · Controle de Rotina')
    expect(tituloPorRota('/capacidade')).toBe('Capacidade · Controle de Rotina')
    expect(tituloPorRota('/historico')).toBe('Histórico · Controle de Rotina')
    expect(tituloPorRota('/revisao')).toBe('Revisão da semana · Controle de Rotina')
    expect(tituloPorRota('/tags')).toBe('Tags · Controle de Rotina')
    expect(tituloPorRota('/decidir')).toBe('Decidir · Controle de Rotina')
    expect(tituloPorRota('/decidir/nova')).toBe('Novo item · Controle de Rotina')
    expect(tituloPorRota('/decidir/abc-123')).toBe('Editar item · Controle de Rotina')
    expect(tituloPorRota('/sugestoes')).toBe('Sugestões · Controle de Rotina')
    expect(tituloPorRota('/perfil')).toBe('Perfil · Controle de Rotina')
    expect(tituloPorRota('/perfil/integracoes')).toBe('Integrações · Controle de Rotina')
    expect(tituloPorRota('/login')).toBe('Login · Controle de Rotina')
    expect(tituloPorRota('/cadastro')).toBe('Cadastro · Controle de Rotina')
    expect(tituloPorRota('/esqueci-senha')).toBe('Esqueci a senha · Controle de Rotina')
    expect(tituloPorRota('/redefinir-senha')).toBe('Redefinir senha · Controle de Rotina')
    expect(tituloPorRota('/ajuda')).toBe('Ajuda — Rotina')
  })

  it('rota desconhecida usa só o sufixo e não tem rótulo', () => {
    expect(tituloPorRota('/xyz/abc')).toBe('Controle de Rotina')
    expect(rotuloPorRota('/xyz/abc')).toBeNull()
    expect(rotuloPorRota('/capacidade')).toBe('Capacidade')
  })

  it('objetivo: detalhe e edição têm rótulos distintos e subpath extra é desconhecido', () => {
    expect(rotuloPorRota('/metas/abc-123')).toBe('Meta')
    expect(rotuloPorRota('/metas/abc-123/editar')).toBe('Editar meta')
    expect(tituloPorRota('/metas/abc-123/outro')).toBe('Controle de Rotina')
  })

  it('não trata subpath extra como detalhe conhecido', () => {
    expect(tituloPorRota('/tarefas/abc/extra')).toBe('Controle de Rotina')
    expect(rotuloPorRota('/tarefas/abc/extra')).toBeNull()
  })

  it('pathname vazio e raiz não têm rótulo', () => {
    expect(tituloPorRota('')).toBe('Controle de Rotina')
    expect(rotuloPorRota('/')).toBeNull()
  })

  it('rotuloPorRota devolve só o nome curto', () => {
    expect(rotuloPorRota('/login')).toBe('Login')
    expect(rotuloPorRota('/cadastro')).toBe('Cadastro')
  })

  it('não casa /tarefas-arquivo com a lista de tarefas', () => {
    expect(rotuloPorRota('/tarefas-arquivo')).toBeNull()
  })

  it('não trata subcaminho de /ajuda como a central', () => {
    expect(tituloPorRota('/ajuda/extra')).toBe('Controle de Rotina')
    expect(rotuloPorRota('/ajuda')).toBe('Ajuda')
  })

  it('trata /decidir/nova como novo item e não como edição', () => {
    expect(tituloPorRota('/decidir/nova')).toBe('Novo item · Controle de Rotina')
    expect(tituloPorRota('/decidir/d-1')).toBe('Editar item · Controle de Rotina')
  })
})
