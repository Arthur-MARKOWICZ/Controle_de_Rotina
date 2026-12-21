import { describe, expect, it } from 'vitest'

import { caminhoIndexMcp, comandoLogin, gerarReceita, HOSTS_MCP } from './receitas'

const URL_API = 'https://rotina.exemplo.com'
const CLONE = '/home/ana/controle_rotina'

describe('receitas por agente', () => {
  it('lista os três hosts na ordem Cursor, Claude Code, Claude Desktop', () => {
    expect(HOSTS_MCP.map((h) => h.nome)).toEqual(['Cursor', 'Claude Code', 'Claude Desktop'])
  })

  it('caminhoIndexMcp: monta <clone>/mcp/dist/index.js', () => {
    expect(caminhoIndexMcp(CLONE)).toBe('/home/ana/controle_rotina/mcp/dist/index.js')
  })

  it('caminhoIndexMcp: ignora barra final e espaços', () => {
    expect(caminhoIndexMcp('  /home/ana/controle_rotina/ ')).toBe('/home/ana/controle_rotina/mcp/dist/index.js')
  })

  it('caminhoIndexMcp: vazio devolve um marcador legível', () => {
    expect(caminhoIndexMcp('')).toBe('/caminho/absoluto/para/controle_rotina/mcp/dist/index.js')
    expect(caminhoIndexMcp('   ')).toBe('/caminho/absoluto/para/controle_rotina/mcp/dist/index.js')
  })

  it('Cursor: JSON válido de mcp.json com a URL da instância e o caminho', () => {
    const { trecho, arquivo } = gerarReceita('cursor', { apiBaseUrl: URL_API, caminhoClone: CLONE })

    const json = JSON.parse(trecho)
    expect(json.mcpServers['controle-rotina']).toEqual({
      command: 'node',
      args: ['/home/ana/controle_rotina/mcp/dist/index.js'],
      env: { CONTROLE_ROTINA_API_BASE_URL: URL_API },
    })
    expect(arquivo).toContain('mcp.json')
  })

  it('Claude Desktop: JSON de claude_desktop_config.json com a mesma URL e caminho', () => {
    const { trecho, arquivo } = gerarReceita('claude-desktop', { apiBaseUrl: URL_API, caminhoClone: CLONE })

    const json = JSON.parse(trecho)
    expect(json.mcpServers['controle-rotina'].args).toEqual(['/home/ana/controle_rotina/mcp/dist/index.js'])
    expect(json.mcpServers['controle-rotina'].env.CONTROLE_ROTINA_API_BASE_URL).toBe(URL_API)
    expect(arquivo).toContain('claude_desktop_config.json')
  })

  it('Claude Code: comando "claude mcp add" com CONTROLE_ROTINA_API_BASE_URL=<url> e o caminho', () => {
    const { trecho } = gerarReceita('claude-code', { apiBaseUrl: URL_API, caminhoClone: CLONE })

    expect(trecho).toContain('claude mcp add')
    expect(trecho).toContain(`CONTROLE_ROTINA_API_BASE_URL=${URL_API}`)
    expect(trecho).toContain('/home/ana/controle_rotina/mcp/dist/index.js')
  })

  it('o trecho muda entre hosts', () => {
    const entrada = { apiBaseUrl: URL_API, caminhoClone: CLONE }
    const trechos = new Set(HOSTS_MCP.map((h) => gerarReceita(h.id, entrada).trecho))

    expect(trechos.size).toBeGreaterThanOrEqual(2)
  })

  it('URL com barra final é normalizada nos trechos', () => {
    const { trecho } = gerarReceita('claude-code', { apiBaseUrl: `${URL_API}/`, caminhoClone: CLONE })

    expect(trecho).toContain(`CONTROLE_ROTINA_API_BASE_URL=${URL_API} `.trimEnd())
    expect(trecho).not.toContain(`${URL_API}/ `)
  })

  it('caminho com aspas ou espaços não quebra o JSON do Cursor', () => {
    const { trecho } = gerarReceita('cursor', { apiBaseUrl: URL_API, caminhoClone: '/home/ana/meu "clone"' })

    expect(() => JSON.parse(trecho)).not.toThrow()
  })

  it('comandoLogin: usa controle-rotina-login com a URL da instância', () => {
    const comando = comandoLogin(URL_API, CLONE)

    expect(comando).toContain('controle-rotina-login')
    expect(comando).toContain(`CONTROLE_ROTINA_API_BASE_URL=${URL_API}`)
  })

  it('nenhum trecho contém senha, token ou e-mail', () => {
    const entrada = { apiBaseUrl: URL_API, caminhoClone: CLONE }
    for (const h of HOSTS_MCP) {
      expect(gerarReceita(h.id, entrada).trecho).not.toMatch(/senha|password|token|@/i)
    }
  })
})
