# Design

## Context

- `AtualizarHabitoRequest.titulo` já é aceito e aplicado por `Habito.atualizar`; a seção "Como medir" de `HabitoPaginaPage` já envia `titulo`. Não há checagem de duplicidade em `HabitoService.criar/atualizar` nem índice único em `habito`.
- `TagService` já resolve o mesmo problema (`existsBy...AndIdNot` + `TagNomeDuplicadoException` 409 + coluna normalizada + UNIQUE). Reaproveitar o padrão.
- Premissas (issue não detalha): vale também na criação (senão dá para criar duplicado e ficar impedido de editar); pausados contam, excluídos não; comparação case-insensitive com trim.

## Goals / Non-Goals

**Goals:** editar título livremente; barrar colisão com 409 claro; testes de borda.

**Non-Goals:** migração/limpeza de duplicatas existentes; índice único no banco; normalizar acentos ou espaços internos; mudanças no mobile.

## Decisions

- **Checagem no service com `existsBy…IgnoreCase`**, não coluna `titulo_normalizado` + UNIQUE como em tag. Motivo: já existem hábitos que podem ter títulos repetidos, então um índice único quebraria a migração. Alternativa descartada: migração que renomeia duplicados (mexe em dados do usuário).
- Repositório: `existsByUsuarioIdAndTituloIgnoreCaseAndDeletedAtIsNull(usuarioId, titulo)` e a variante `…AndIdNot`. `titulo` já chega com `trim()` do record.
- No `atualizar`, só checar quando `request.titulo() != null`; excluir o próprio hábito via `IdNot` (cobre reenviar o mesmo título).
- Exceção `HabitoTituloDuplicadoException` (409, `title` "Hábito já existe", propriedade `titulo`), no estilo de `TagNomeDuplicadoException`.
- Front: nenhum fluxo novo; `HabitoPaginaPage` já exibe `ApiError.message` em `erroSecao` e não toca em `habito` na falha. Só garantir por teste; se a mensagem do ProblemDetail não chegar (usar `detail`), ajustar o mapeamento.

## Risks / Trade-offs

- [Corrida: duas requisições simultâneas criam o mesmo título] → aceito; sem UNIQUE no banco. `shortcut:` checagem só no service, subir para índice parcial único quando os dados forem saneados.
- [Hábito antigo duplicado fica "preso"?] → não: enviar o próprio título é permitido e atualizações sem `titulo` não checam.
- [Reproduzir "não consigo alterar o título"] → o código parece permitir; primeiro teste (IT de troca de título) confirma. Se falhar, a causa raiz entra neste mesmo change.
