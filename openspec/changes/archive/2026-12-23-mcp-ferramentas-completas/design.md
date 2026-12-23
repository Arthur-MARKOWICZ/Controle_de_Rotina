# Design

## Context

O agente autenticado por código só passa pela lista `ROTAS_AGENTE` (método + caminho) do `JwtAuthenticationFilter`. O MCP é um cliente REST fino (ADR-0001): `server.ts` registra a ferramenta com zod, `api-client.ts` chama a API com tipos de `schema.d.ts`. Todos os endpoints necessários já existem.

## Goals / Non-Goals

**Goals:** expor as áreas que faltam reusando o padrão atual, sem afrouxar as proteções existentes.

**Non-Goals:** escopos por agente ou por tier (#271); idempotência genérica por chave.

## Decisions

1. **Uma ferramenta por operação, mesmo padrão das atuais.** Alternativa: poucas ferramentas com parâmetro `acao`; descartada porque mistura schemas e piora a escolha pelo agente.
2. **Reduzir a repetição com um helper no `server.ts`** que envolve `try/textResult/errorResult` para as ferramentas novas. As 21 atuais não são reescritas. Se o arquivo ficar grande demais, separar o registro por área.
3. **Allowlist continua explícita**, uma entrada por rota. Curingas (`/habitos/**`) liberariam `DELETE`, `restore` e rotas futuras. Nas áreas novas o `{id}` só casa com UUID, então `/habitos/do-dia` tem entrada própria e `/habitos/panorama` e `/projetos/reservas` ficam negadas; as rotas antigas não mudam.
4. **Restrições no backend, não no MCP.** O filtro marca a requisição de agente com um atributo; os controllers de hábito e projeto o leem. Checar só no MCP não vale contra quem usa o token direto e não cobre hábito fora da agenda do dia.
5. **Conclusão repetida:** antes de materializar o slot, se a sessão é de agente e já há cumprimento concluído na data, lançar 409. A web mantém o cumprimento adicional.
6. **PATCH:** nos schemas zod, ausente não altera e `null` é enviado quando o contrato aceita `null` (mesma semântica da API).

## Risks / Trade-offs

- Agentes já conectados ganham escrita nas áreas novas sem novo consentimento → a tela e o README dizem o que mudou; revogar e reconectar continua disponível.
- Duas conclusões simultâneas do mesmo hábito podem passar pela checagem → aceito; o caso real é a retentativa em sequência.
- `lancar_metrica_habito` não é idempotente → a descrição avisa e oferece o valor absoluto.
- Sessão obtida por senha (`login`, `--senha`) é web e não recebe as restrições (4 e 5) nem a allowlist. Comportamento atual, não muda aqui.
- Tarefa criada por agente não publica o evento de issue automática (checado em `TarefaService`, ponto único de criação). O MCP consulta o projeto e devolve `aviso`, sem mudar o contrato. A issue pode ser criada depois pelo app.
- Muitas ferramentas aumentam o contexto do agente → descrições curtas.
- `concluir_habito` em hábito de métrica segue a regra atual da API; a descrição manda usar as ferramentas de métrica.

## Migration Plan

Deploy do backend e do frontend; depois `pnpm build` no MCP. Sem migração de banco. Rollback: reverter o commit; o MCP novo contra backend antigo recebe 403 sem efeito colateral.
