# Design

## Context

Há três integrações em `integracao/` (GitHub, Google, Slack), cada uma com cliente `RestClient`, chave própria no `TokenCifrador` e card em Integrações. `TarefaService.criar` rejeita prazo passado, aplica os padrões de prioridade e duração e publica os eventos de tarefa. Tarefas só têm soft delete. O Slack é o molde mais próximo.

Fatos da API do Notion (documentação oficial, lida em 23/12/2026):

- Bases são "data sources": `POST /v1/search` com `filter: {property: "object", value: "data_source"}`; o nome vem em `title[].plain_text`. Esquema em `GET /v1/data_sources/{id}`.
- `POST /v1/data_sources/{id}/query`: 100 por página, `next_cursor`, teto de 10.000 (`request_status`), lixeira sempre excluída.
- Na versão `2026-12-01` a consulta devolve **só o título** em `properties`, a menos que `filter_properties` liste as colunas.
- Cerca de 3 req/s; 429 com `Retry-After`. 401 token inválido; 404 base não compartilhada; 403 integração sem permissão de leitura.

## Goals / Non-Goals

**Goals:** importação previsível e idempotente, sem dependência nova.
**Non-Goals:** fila ou job assíncrono, guardar o mapeamento, OAuth, fontes além do Notion (nada de abstração de "importador").

## Decisions

1. **Token de integração interna**, em `notion_conexao(id, usuario_id unique, token_cifrado, created_at)` com cascade da conta. OAuth exigiria registrar uma integração pública. Chave própria `APP_NOTION_TOKEN_ENCRYPTION_KEY`, como nas outras; sem ela, indisponível. O token é validado com uma busca antes de gravar; conectar de novo substitui o token.
2. **Dedup por coluna `tarefa.notion_page_id`** com `UNIQUE (usuario_id, notion_page_id)`, como o vínculo do GitHub. Cobre tarefas apagadas. Deduplicar por título foi rejeitado.
3. **Endpoints** sob `/integracoes/notion` (prefixo já no proxy): `GET`, `PUT` (token), `DELETE`, `GET /bases`, `GET /bases/{id}/colunas`, `POST /previa`, `POST /importacoes`. O corpo dos dois últimos é `{baseId, prazo?, estimativa?, unidade, conclusao?}`, com ids de coluna.
4. **O servidor relê o Notion na importação** e usa a mesma função pura de planejamento da prévia. O cliente nunca envia linhas. A regra de avisos fica nessa função, com `Clock`.
5. **Gravação em uma única transação**, depois de toda a leitura (HTTP fora de transação), chamando `TarefaService.criar` por linha e gravando o `notion_page_id`. Violação da unicidade desfaz tudo e vira 409. Transação por linha foi rejeitada: sucesso parcial é mais difícil de explicar.
6. **Versão fixa `2026-12-01`** com `filter_properties` contendo título e colunas escolhidas.
7. **429:** repetir respeitando `Retry-After` quando for de até 5 s, no máximo 2 vezes; senão, falhar.
8. **Erros** em ProblemDetail: 422 token/base/coluna, 409 não conectado/revogado/concorrência, 429, 502 Notion, 503 não configurado. Nunca 401, que dispararia o refresh de sessão no front.
9. **Conclusão por status:** opções do grupo `Complete` do esquema (`status.groups[].option_ids`).

10. **Uma prévia ou importação por usuário**, com trava em memória (instância única); 409. O card repete a prévia recusada, porque trocar uma escolha não cancela a anterior no servidor.
11. **Prazo total de 40 s** por pedido (esquema e páginas), conferido antes de cada chamada e de cada espera de 429; com o read-timeout de 10 s fica abaixo dos 60 s do proxy. Estourar vira 502 (ou 429, se o que não cabe é a espera).
12. **Uma proposta por importação:** `TarefaService.criarImportada` não replaneja nem publica eventos por linha (e descarta prazo que venceu durante o lote); um `TarefaAlteradaEvent` e o replanejamento rodam uma vez depois do laço. `TarefaCriadaEvent` não é publicado: tarefa importada não tem projeto, logo não vira issue.

## Risks / Trade-offs

- [Importação de 500 linhas segura a requisição] → teto de 500 e uma única proposta por importação (decisão 12); o teste de integração mede o tempo, com plano aprovado.
- [Nome do grupo de concluídos pode não ser `Complete`] → conferir numa base real antes do PR; a prévia mostra o que entra.
- [Página duplicada no Notion tem id novo] → é uma tarefa nova; a prévia mostra.
- [Criação automática de issue no GitHub] → só dispara com projeto ligado a repositório, e a importação não define projeto.

## Migration Plan

Migração só adiciona tabela e coluna anulável; rollback da aplicação é seguro. Sem a chave, o card aparece como indisponível. Numerar a migração na hora de implementar: há outras branches abertas disputando a V44.
