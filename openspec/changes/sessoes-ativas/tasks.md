# Tasks

Cada unidade com lógica segue o 1+3+3. Tempo por `Clock` fixo. Mocks do Vitest com `vi.mocked(...)`.

## 1. Banco

- [x] 1.1 Criar `V51__refresh_token_sessao.sql` com colunas anuláveis, índice parcial e backfill dos tokens ativos (MCP: `sessao_id = agente_id`). Conferir inserts diretos em `AuthSessaoIT`.

## 2. Backend: sessão e revogação

- [x] 2.1 Mapear as colunas em `RefreshToken`; login cria `sessao_id`; rotação copia id/início/dispositivo e atribui preguiçosamente se faltar.
- [x] 2.2 Derivar dispositivo de `X-Cliente` ou User-Agent; ignorar cabeçalho inválido/longo; nunca gravar IP.
- [x] 2.3 Motivos de revogação; MANUAL (inclusive token anterior da cadeia) → 401 sem `revogarTodos`; checagem antes da janela de 10 s; reler motivo na corrida; logout e reuso verdadeiro preservados; senha usa `SENHA`.
- [x] 2.4 `GET /auth/sessoes`, `DELETE /auth/sessoes/{id}`, `POST /auth/sessoes/revogar-outras`; cookie identifica a atual; 404 uniforme; 403 MCP; lock advisory; endpoints fora da allowlist.
- [x] 2.5 IT Testcontainers cobrindo rotação, listagem, 404 alheio, idempotência, revogar-outras, MANUAL, reuso, senha, concorrência, 403, backfill, não autenticado, `X-Cliente` inválido.

## 3. Contrato

- [x] 3.1 Regenerar `contract/openapi.json`, `frontend/frontend-web` e `mcp` (`gerar:contrato`). Sem tools MCP novas.
- [x] 3.2 Atualizar a lista em `API_PROXY.md` (`/auth` já cobre o prefixo).

## 4. Web

- [x] 4.1 Estender `ConfirmDialog` / `useConfirmDialog` com opções novas e opcionais.
- [x] 4.2 Card `SessoesAtivas` em `/perfil/seguranca`; atalho e descrição; recarga após troca de senha; testes 1+3+3 e matriz do cliente.

## 5. Android

- [x] 5.1 Enviar `X-Cliente: android/<versão>` (valor próprio não vazio em debug), pelo menos em login e refresh.
- [x] 5.2 Botão no Perfil, `Destino.SessoesAtivas`, tela com lista/encerrar/encerrar outras; testes do ViewModel e do cabeçalho.

## 6. OpenSpec

- [x] 6.1 Validar a change com `npx @fission-ai/openspec validate sessoes-ativas --strict`.
