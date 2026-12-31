# Proposal

## Why

"Meta" é o termo que as pessoas usam para planos de ano novo, mas o app diz "Objetivo" (issue #314). Trocar o nome antes das novidades de metas (#315 a #321) evita criar telas e textos novos já com a palavra errada.

## What Changes

- **Textos do módulo:** "Objetivo" vira "Meta" na web, no Android, na ajuda, na política de privacidade, na tela de autorização do agente, nos erros da API e nas descrições das ferramentas do MCP. Os rótulos de status concordam: Ativas, Encerradas, "Concluída em", "Arquivada em".
- **Endereço da página:** a tela passa a abrir em `/metas`. Links `/objetivos...` redirecionam e mantêm id, filtros e página.
- **Hábitos:** para não haver duas "metas", "Meta diária" vira "Alvo diário", "Meta batida" vira "Alvo batido" e "Meta atingida" vira "Alvo atingido", na web e no Android.
- **BREAKING (texto de erro):** o `title` dos erros do módulo muda (ex.: "Objetivo não encontrado" → "Meta não encontrada"), e "Meta diária inválida" vira "Alvo diário inválido". Status HTTP e propriedades não mudam. Nenhum cliente do repositório decide fluxo por esses textos.

**Não muda:** tabelas, classes, `/objetivos` na API, campos (`objetivoIds`, `metaDiaria`, `metaMaxima`), chaves do export e nomes das ferramentas do MCP.

**Fora do escopo:** qualquer comportamento novo de metas (change `metas-periodo-alvo-planejamento`) e a palavra "objetivo" em sentido comum, como "tarefas de um mesmo objetivo" na tela de projetos do Android.

**Dependência:** os deltas partem do texto que estas changes deixam na spec principal. Arquivar antes, nesta ordem: `objetivos-itens-vinculados-ui`, `objetivos-barra-progresso`, `objetivos-historico-evolucao`, `contador-metrica-habitos` e `habito-form-titulo-primeiro`.

## Capabilities

### New Capabilities

Nenhuma.

### Modified Capabilities

- `objetivo` e `objetivo-evolucao`: `title` e `detail` dos erros.
- `ui-objetivo`: nome, rota `/metas`, redirecionamento dos links antigos e textos da tela.
- `ui-carregamento-paginas`: URL usada no exemplo de drawer.
- `ui-marco`: texto que explica as horas em metas.
- `ui-mcp-autorizacao`: nome do módulo na lista de permissões.
- `mcp-ferramentas-rotina`: descrições falam em meta; nomes das ferramentas ficam.
- `habito-metrica`: `title` do erro de alvo diário.
- `ui-habito-metrica`, `ui-habito-historico`, `ui-habito-card-acoes`, `ui-habito-formulario-ordem` e `ui-conclusao-animacao`: "meta" do hábito vira "alvo" nos textos visíveis.

## Impact

- **Backend:** mensagens em `shared/exception/Objetivo*Exception`, `SubtarefaObjetivoException` e `MetaDiariaInvalidaException`, e os testes que conferem `$.title`.
- **Frontend web:** `App.tsx` (rotas), `layout/` (AppShell, MenuMais, atalhos, PaletaComandos, documentTitle), `objetivo/`, `habito/`, `conclusao/`, `marco/`, `ajuda/conteudoAjuda.ts`, `legal/PrivacidadePage.tsx` e `mcp/McpAutorizarPage.tsx`.
- **Android:** `HabitoFormTela`, `HabitoFormViewModel`, `ValidacaoHabito`, `Regras` e `ConclusaoAnimacao`.
- **MCP:** `title` e `description` das ferramentas em `ferramentas-rotina.ts`, e o `README.md`.
- **Proxy:** `/metas` é só tela e não entra no proxy. `/objetivos` continua lá para a API. `API_PROXY.md` ganha a nota.
- **Contrato OpenAPI:** nenhum formato muda.
