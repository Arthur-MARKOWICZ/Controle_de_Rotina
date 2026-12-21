## Context

Ver `proposal.md` para a motivação. Estado atual relevante: a instalação do GitHub App define quais repositórios o app enxerga; o backend não consegue adicioná-los (isso é feito no GitHub) e `StatusIntegracaoGithubResponse` nunca expõe o `installationId`. `GithubAppClient.buscarInstalacao` já chama `GET /app/installations/{id}`. O histórico da semana faz 9 chamadas (2 semanas + 7 dias). Nenhuma das telas usa `PageHeader` de forma completa nas páginas de detalhe. Os comparativos escolhidos estão em `.ui-opcoes/` (integrações op. 1, repo op. 3, edição op. 1, histórico op. 1+4, plano op. 1, detalhe op. 5).

## Goals / Non-Goals

**Goals:**
- Levar o usuário direto à página do GitHub para liberar repositórios, sem expor o `installationId` na API de status.
- Reduzir o histórico semanal a 3 chamadas.
- Um `PageHeader` reutilizável para as três páginas de detalhe.

**Non-Goals:**
- Alterar o modelo de dados (sem migração) ou permitir vários repositórios por projeto.
- Mudar o motor do plano ou criar horários nos blocos.

## Decisions

1. **URL de gerenciamento em endpoint próprio (`GET /integracoes/github/gerenciar`)**, montada no backend a partir de `html_url` da resposta de `/app/installations/{id}`; fallback: montar pelo tipo da conta (`User` → `/settings/installations/{id}`, `Organization` → `/organizations/{login}/settings/installations/{id}`). Alternativa descartada: campo `urlGerenciar` no status, que faria uma chamada ao GitHub em todo carregamento e exporia o id em respostas frequentes. O endpoint só é chamado ao clicar em "Liberar mais", e fica no prefixo já proxiado.
2. **Série diária em `GET /historico/semana/dias`** reutilizando a regra de `HistoricoService.dia` em um laço de 7 dias dentro de uma única transação de leitura. Alternativa: agregar em SQL por `date_trunc`; fica para quando houver problema de desempenho (`shortcut` documentado no código).
3. **Preferência Resumo/Tabela** guardada em `localStorage` (chave por usuário não é necessária: já é por navegador). Alternativa: salvar no perfil do usuário; descartada por exigir API e migração para ganho pequeno.
4. **Combobox de repositório** novo componente em `components/`, com roles ARIA `combobox/listbox`, filtrando no cliente (a lista já vem inteira do backend). Reaproveita o dado de projetos para marcar repositórios em uso.
5. **`PageHeader` estendido** com props opcionais `voltar`, `badges`, `destaque` (métrica) e `menu`; páginas existentes continuam funcionando sem elas. Alternativa: criar `DetalheHeader`; descartada para não duplicar o componente.
6. **Alterações não salvas** com `useBlocker` do react-router + `beforeunload`, comparando o estado do formulário com o último estado salvo.
7. **Barra fixa do plano** com `position: sticky; bottom` dentro do contêiner da página, respeitando a navegação inferior do mobile via `padding-bottom` e `env(safe-area-inset-bottom)`.
8. **"Criar projeto" a partir de um repositório** navega para o formulário de novo projeto com `?repo=<id>` pré-selecionado; não cria nada sozinho.

## Risks / Trade-offs

- [GitHub muda o formato de `html_url`] → usar o fallback por tipo de conta e testar os dois ramos.
- [Barra fixa disputa espaço com a navegação inferior no mobile] → validar em tela estreita no teste manual; se brigar, a barra sobe acima da navegação.
- [Endpoint de série diária pesa no banco] → 7 consultas por chamada, mesmo custo de hoje por requisição, mas sem 6 round-trips; medir depois.
- [Combobox acessível dá trabalho] → cobrir teclado (setas, Enter, Esc) em teste.
- [Mudança ampla em uma só change] → tarefas agrupadas por área, cada grupo com testes e verificável isoladamente.

## Migration Plan

Sem migração de dados. Deploy normal: backend primeiro (endpoints novos são aditivos), depois o front. Rollback: reverter o front; os endpoints novos podem ficar. Regenerar o contrato (`ContratoOpenApiIT`, `gerar:contrato` no front e no MCP) e subir os limites de cobertura se o piso mudar.

## Open Questions

- Texto exato dos avisos (ex.: título do estado vazio do repositório); definir na implementação com revisão rápida.
