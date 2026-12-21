export type HostMcp = 'cursor' | 'claude-code' | 'claude-desktop'

export const HOSTS_MCP: { id: HostMcp; nome: string }[] = [
  { id: 'cursor', nome: 'Cursor' },
  { id: 'claude-code', nome: 'Claude Code' },
  { id: 'claude-desktop', nome: 'Claude Desktop' },
]

export type EntradaReceita = { apiBaseUrl: string; caminhoClone: string }

const NOME_SERVIDOR = 'controle-rotina'

const semBarraFinal = (texto: string) => texto.trim().replace(/\/+$/, '')

/** `<clone>/mcp/dist/index.js`; sem clone informado, um marcador legível. */
export function caminhoIndexMcp(clone: string): string {
  return `${semBarraFinal(clone) || '/caminho/absoluto/para/controle_rotina'}/mcp/dist/index.js`
}

function aspearShell(texto: string): string {
  return /^[\w./:=@-]+$/.test(texto) ? texto : `'${texto.replace(/'/g, `'\\''`)}'`
}

function jsonMcp({ apiBaseUrl, caminhoClone }: EntradaReceita): string {
  return JSON.stringify(
    {
      mcpServers: {
        [NOME_SERVIDOR]: {
          command: 'node',
          args: [caminhoIndexMcp(caminhoClone)],
          env: { CONTROLE_ROTINA_API_BASE_URL: semBarraFinal(apiBaseUrl) },
        },
      },
    },
    null,
    2,
  )
}

export function gerarReceita(host: HostMcp, entrada: EntradaReceita): { arquivo: string; trecho: string } {
  switch (host) {
    case 'cursor':
      return { arquivo: '~/.cursor/mcp.json (ou .cursor/mcp.json no projeto)', trecho: jsonMcp(entrada) }
    case 'claude-desktop':
      return {
        arquivo: 'claude_desktop_config.json (Configurações > Desenvolvedor > Editar configuração)',
        trecho: jsonMcp(entrada),
      }
    case 'claude-code':
      return {
        arquivo: 'Rode no terminal',
        trecho: [
          `claude mcp add ${NOME_SERVIDOR}`,
          `-e CONTROLE_ROTINA_API_BASE_URL=${aspearShell(semBarraFinal(entrada.apiBaseUrl))}`,
          `-- node ${aspearShell(caminhoIndexMcp(entrada.caminhoClone))}`,
        ].join(' '),
      }
  }
}

/** Autoriza o agente: mostra um código para aprovar no app (sem senha no terminal). */
export function comandoLogin(apiBaseUrl: string, caminhoClone: string): string {
  const loginCli = caminhoIndexMcp(caminhoClone).replace(/index\.js$/, 'login-cli.js')
  return `# controle-rotina-login\nCONTROLE_ROTINA_API_BASE_URL=${aspearShell(semBarraFinal(apiBaseUrl))} node ${aspearShell(loginCli)}`
}
