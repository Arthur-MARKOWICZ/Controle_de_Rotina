# Proposta: importar uma base do Notion como tarefas (issue 222)

## Why

Quem planeja no Notion redigita cada tarefa no app. Uma importação manual de uma base (título, prazo, estimativa) remove esse trabalho sem assumir os custos de uma sincronização.

## What Changes

- Conexão com o Notion por token de integração interna colado pelo usuário (sem OAuth), guardado cifrado.
- Escolha de uma base acessível ao token e das colunas de prazo, estimativa (minutos ou horas) e conclusão. O título é sempre a coluna de título da base.
- Prévia com avisos antes de gravar; campos ausentes ou fora do padrão viram aviso, não erro.
- Linhas concluídas ficam de fora; reimportar não duplica.
- Card "Notion" em Integrações (opção 1 de `.ui-opcoes/notion-importar.html`).
- Fora do escopo: sincronização contínua, atualizar tarefas já importadas, escrever no Notion, corpo da página, subtarefas, projetos, tags, OAuth, importação por arquivo, ferramenta MCP.

## Capabilities

### New Capabilities

- `notion-importacao`: conexão com o Notion, leitura da base e criação idempotente de tarefas.
- `ui-notion-importacao`: card de conexão, mapeamento, prévia e importação.

### Modified Capabilities

## Impact

- Backend: pacote `integracao/notion`, migração (tabela `notion_conexao`, coluna `tarefa.notion_page_id`), export de dados, `ApiExceptionHandler`.
- Contrato: `contract/openapi.json` e tipos gerados (front e MCP).
- Front: card, rota `/perfil/integracoes/notion`, item no menu, página de privacidade. Sem prefixo novo no proxy (`/integracoes` já existe).
- Configuração: `APP_NOTION_TOKEN_ENCRYPTION_KEY`.
- Dependência externa: API do Notion (`Notion-Version: 2026-12-01`). Nenhuma biblioteca nova.
