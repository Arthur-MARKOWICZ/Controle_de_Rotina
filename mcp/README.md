# MCP — controle de rotina

Servidor [Model Context Protocol](https://modelcontextprotocol.io) em stdio que
atua como cliente da API REST. Decisão:
[ADR-0001](../docs/decisions/0001-mcp-cliente-rest-stdio.md).  
Plano: [`plans/negocio/mcp.md`](../plans/negocio/mcp.md).

## Autenticação (estilo mobile)

1. Configure só a URL da API no host MCP.
2. Prefira o CLI local, que **não pede senha**: ele mostra um código e uma URL,
   você aprova no app (já logado) e o CLI recebe a sessão:

```bash
cd mcp
CONTROLE_ROTINA_API_BASE_URL=http://localhost:8080 pnpm auth-login
# Código: WDJB-MJHT
# Autorize em: http://localhost:8080/mcp/autorizar?codigo=WDJB-MJHT
```

   Use `pnpm auth-login` (não `pnpm login` — esse é o login do npm). O código vale
   10 minutos; o CLI consulta a cada 5 s. Se o front estiver em outra origem, abra
   o app em `/mcp/autorizar` e digite o código. O agente aparece (e pode ser
   revogado) em `/perfil/integracoes/mcp`.
   O rótulo do agente vem do sistema operacional e de `CONTROLE_ROTINA_MCP_HOST`
   (ex.: `Cursor`), por exemplo "Linux, Cursor".
   O agente conectado por código só alcança tarefas, capacidades, planos, execuções,
   histórico, hábitos, decidir, projetos, metas, tags e a leitura do próprio
   perfil (`GET /me`); o resto da API (exclusões, alterar o perfil, integrações e
   campos do GitHub no projeto, autorizar ou revogar agentes) responde `403` "Agente
   sem permissão". Agentes já conectados ganham as áreas novas sem nova
   autorização (revogue para retirar o acesso). O intervalo entre consultas nunca é menor que 1 s.
   Para o fluxo antigo, com e-mail e senha no terminal: `pnpm auth-login --senha`
   (essa sessão é uma sessão web comum, **sem** a restrição de agente, e não aparece
   na lista de agentes).
3. Alternativa: chame a tool `login` no host MCP (a senha passa pelo contexto
   do agente — evite quando possível).
4. Access + refresh ficam em `~/.config/controle-rotina/mcp-session.json` (ou
   `CONTROLE_ROTINA_SESSION_PATH`), modo `0600`.
5. Em `401`, o cliente renova via `/auth/refresh` e repete a chamada uma vez.
6. Se o refresh falhar, as tools respondem `AUTH_REQUIRED` pedindo
   `pnpm auth-login` de novo.

As tools e o CLI **não** devolvem tokens nem ecoam a senha.

## Tools

| Tool | Ação |
|---|---|
| `login` / `logout` / `auth_status` | Sessão local (`login` = fallback) |
| `get_user_email` | Consulta **somente** o e-mail da conta |
| `list_tarefas` / `get_tarefa` / `create_tarefa` / `update_tarefa` / `acoes_lote_tarefas` | Tarefas |
| `get_capacidade_resolvida` / `set_capacidade_override` | Capacidade |
| `get_plano` / `gerar_plano` / `add_bloco_plano` / `remove_bloco_plano` / `aprovar_plano` | Plano do dia |
| `list_execucoes` / `iniciar_execucao` / `concluir_execucao` / `abortar_execucao` | Execução |
| `historico_dia` / `historico_semana` | Histórico |
| `list_habitos` / `get_habito` / `list_habitos_do_dia` / `create_habito` / `update_habito` / `pausar_habito` / `reativar_habito` / `concluir_habito` / `lancar_metrica_habito` / `definir_valor_metrica_habito` / `historico_habito` | Hábitos |
| `list_decidir` / `get_decidir` / `create_decidir` / `update_decidir` / `promover_decidir` | Decidir |
| `list_projetos` / `get_projeto` / `create_projeto` / `update_projeto` / `arquivar_projeto` / `reativar_projeto` | Projetos (sem campos do GitHub) |
| `list_objetivos` / `get_objetivo` / `create_objetivo` / `update_objetivo` / `concluir_objetivo` / `arquivar_objetivo` / `reabrir_objetivo` | Metas (início, prazo e alvo; filtro por `ano` ou `semPeriodo`) |
| `list_itens_objetivo` / `evolucao_objetivo` | Itens e evolução da meta |
| `list_lancamentos_objetivo` / `lancar_avanco_objetivo` / `corrigir_lancamento_objetivo` | Avanço de meta com alvo manual |
| `roteiro_planejar_meta` | Roteiro para sugerir hábitos e tarefas de uma meta |
| `list_tags` / `create_tag` / `update_tag` | Tags |

`create_tarefa` e `update_tarefa` aceitam `objetivoIds` (metas); na edição, omitir mantém os vínculos.

`lancar_avanco_objetivo` devolve o `lancamentoId` usado, também no erro (junto com a `data`): repetir com ele não soma duas vezes, e a resposta avisa quando o lançamento já existia.

`concluir_habito` por agente recusa (`409`) um hábito já concluído no dia.

Fora do escopo: mutação/consulta de perfil além do e-mail, exclusão e restauração,
reordenação, reservas e esperas de projeto, panorama de hábitos, histórico de
métrica, remoção de lançamento e criação de metas em lote, integrações,
calendário, propostas de replanejamento, MFA.

Tarefa criada pelo agente não vira issue no GitHub, mesmo em projeto com issue automática; a resposta traz um `aviso`.

## Roteiro de sugestões para uma meta

O prompt `planejar_meta` (id da meta opcional) pede ao agente que leia a meta, os hábitos e a capacidade, proponha hábitos e tarefas e crie só o que você aprovar. Em clientes com suporte a prompts ele vira um comando. No Claude Code, com o servidor registrado como `controle-rotina`:

```text
/mcp__controle-rotina__planejar_meta 7f000000-0000-0000-0000-000000000001
```

Sem comando, basta pedir na conversa ("me dê ideias do que fazer para a meta Ler 12 livros"): o agente usa a ferramenta `roteiro_planejar_meta`, que devolve o mesmo texto.

## Configuração

```bash
cd mcp
export CONTROLE_ROTINA_API_BASE_URL=http://localhost:8080   # o MCP não lê .env
pnpm install
pnpm test
pnpm build
```

Variáveis:

- `CONTROLE_ROTINA_API_BASE_URL` — origem HTTP(S) da API (obrigatória)
- `CONTROLE_ROTINA_SESSION_PATH` — arquivo de sessão (opcional)

## Cursor (`mcp.json`)

```json
{
  "mcpServers": {
    "controle-rotina": {
      "command": "node",
      "args": ["/caminho/absoluto/para/controle_rotina/mcp/dist/index.js"],
      "env": {
        "CONTROLE_ROTINA_API_BASE_URL": "http://localhost:8080"
      }
    }
  }
}
```

Depois de conectar o servidor, rode `pnpm auth-login` no terminal (recomendado)
ou peça ao agente a tool `login`. Em desenvolvimento sem build: `"command": "pnpm"`,
`"args": ["--dir", ".../mcp", "exec", "tsx", "src/index.ts"]`.

## Privacidade

Não registre tokens, Authorization, cookies, senhas, e-mail em falhas de auth
nem títulos de tarefas em logs do host. O processo MCP só escreve banner em
**stderr**.

## Testes

```bash
cd mcp && pnpm test
cd mcp && pnpm test:coverage   # cobertura em coverage/; gate em vitest.config.ts
```

Roda no CI (`deploy.yml`, job `validate`). Regra mínima de cenários (1 feliz + 3 anomalias + 3 erros) e catraca de cobertura: `AGENTS.md` → Testes.

## Tipos do contrato

`src/schema.d.ts` é gerado de `../contract/openapi.json` (`pnpm gerar:contrato`, commitar o resultado). `api-client.ts` usa aliases (`CreateTarefaInput`, `UpdateTarefaInput`, `Prioridade`, `StatusTarefa`). As listagens chegam como `{ content, page: { size, number, totalElements, totalPages } }`.
