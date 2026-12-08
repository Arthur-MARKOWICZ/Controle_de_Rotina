# Design

## Decisões

- **Opção 5 do comparativo** (`.ui-opcoes/h10-drawer-status-zona-risco.html`): nada de novo no topo além do badge; Estado e Zona de risco ao fim, coerente com H-07 (Título primeiro).
- **Cabeçalho:** `Drawer` ganha prop opcional `headerEnd?: ReactNode`, renderizada entre o título e o botão fechar. Alternativa descartada: mudar `title` para ReactNode (quebra `aria-labelledby` e testes).
- **Pausar/Reativar no drawer:** novas funções em `HabitoDrawer.tsx` chamam `pausarHabito`/`reativarHabito`, então `setHabito(resp)` e `aoAtualizar(resp)`. NÃO resetam `values`, `inicial`, `tagIds` nem `objetivoIds`: assim o dirty-check (`formularioAlterado`) segue válido e nada digitado se perde. Verificar que `alterado` não depende de `habito.status`.
- **Sem confirmação ao pausar:** é reversível e o toast avisa; só Excluir mantém o diálogo.
- **Sessão ativa:** o drawer lê `useSessaoAtiva()` (mesma fonte do `HabitoCard`); Pausar desabilitado com `aria-describedby` apontando para a dica quando `sessao?.habitoId === habito.id`.
- **Erros:** reaproveitam `erro`/`InlineAlert` e `mensagemErro` já existentes; 409 mostra a mensagem do servidor (`ApiError`).
- **Estado de carregamento:** `acaoEstado` ('pausando' | 'reativando' | null) desabilita os botões do bloco e usa `aria-busy`.
- **Excluir:** mesma `handleExcluir`; só muda o lugar e a classe (`btn--danger` com contorno) dentro de `.habito-zona-risco`.

## Riscos

- Conflito com `habito-validacao-por-campo` (task 1.4 mexe em `HabitoDrawer.tsx`/`habitos.css`).
- Status em `habito` pode ficar defasado se outro dispositivo pausar; o 409 cobre o caso.

## Fora do escopo

Card da lista, backend, contrato OpenAPI, proxy, mobile.
