# Design

## Context

Motivação em `proposal.md`. Pontos do código que condicionam a abordagem:

- `/objetivos` é compartilhado entre tela e API: `nginx.conf` e `vite.config.ts` decidem pelo `Accept`. A tela mora em `App.tsx` (`/objetivos`, `/objetivos/nova`, `/objetivos/:id`, `/objetivos/:id/editar`).
- A visão da lista fica na URL (`?visao=encerrados&page=1`), e links antigos `?status=CONCLUIDO|ARQUIVADO` já são reescritos por `ObjetivosPage`.
- `AppShell` usa expressões regulares sobre `/objetivos` para saber quando detalhe e drawer são a mesma página. `documentTitle.ts`, `atalhos.ts` e `PaletaComandos.tsx` também têm o caminho.
- "Meta" já é usada nos hábitos, na web e no Android, com regras espelhadas nos dois (`metrica.ts` e `Regras.kt`).
- Os cinco clientes de erro (web, Android, MCP) mostram o `detail` ou o `title` recebido. Só "Conta excluída" é comparado por texto, e ele não muda.

## Goals / Non-Goals

**Goals:** trocar o que o usuário lê, com diff pequeno e sem migração.

**Non-Goals:** renomear código, tabelas, classes CSS, arquivos, capacidades do OpenSpec ou a API.

## Decisions

### 1. Nome interno continua "objetivo"

Só textos visíveis e a rota da tela mudam. Nas specs, "objetivo" na prosa segue como nome da entidade, e o que está entre aspas é o texto que o usuário vê.

*Alternativa descartada:* renomear tudo. Exigiria migração, quebraria o MCP e o app Android já instalado, que chama `/objetivos`.

### 2. `/metas` só na SPA, com uma rota de redirecionamento

As rotas da tela passam para `/metas`. Uma rota `/objetivos/*` renderiza um componente que troca só o prefixo e faz `<Navigate replace>` preservando `search`, `hash` e `state`. O `replace` evita que o botão Voltar prenda a pessoa no endereço antigo.

`/metas` não precisa de proxy: `location /` do nginx e o Vite já devolvem o `index.html`. Para isso o `/me` do proxy, que casava por prefixo e engolia `/metas`, passa a valer só para o segmento inteiro (`location ~ ^/me(/|$)` e chave regex no Vite). A `location ^~ /objetivos` continua igual, porque serve a API e entrega o HTML que executa o redirecionamento.

*Alternativa descartada:* `301` no nginx. Não cobriria `npm run dev` e exigiria separar de novo HTML de JSON.

### 3. Valores internos na URL ficam

`?visao=encerrados`, `?status=` antigo e o id de seção `objetivos` da ajuda não mudam. São identificadores, e mantê-los preserva links salvos.

### 4. Atalho continua `G` + `O`

Só a descrição muda para "Ir para Metas". Trocar a tecla quebraria o hábito de quem já usa, e a issue não pede isso.

### 5. Concordância de gênero

`STATUS_LABEL` é usado em metas: passa a "Ativa", "Concluída", "Arquivada". As visões viram "Ativas" e "Encerradas". Rótulos de projeto e hábito não mudam. Conferir que nenhum mapa de rótulos é compartilhado entre módulos antes de alterar.

### 6. "Alvo" nos hábitos

`metaDiaria`, `metaMaxima` e `CampoHabito.META` ficam no código e no contrato. Mudam os rótulos, os textos dos selos e as mensagens de validação, com o mesmo texto na web, no Android e no `detail` da API ("Informe um alvo entre 1 e 100000.").

## Risks / Trade-offs

- [Texto antigo esquecido] → busca final por `objetivo` e `meta` nos textos dos quatro projetos, com a lista de exceções conferida à mão.
- [App Android antigo mostra "Objetivos" até atualizar] → aceito; só o rótulo difere, e a API não muda.
- [Alguém fora do repositório compara `title`] → marcado como BREAKING na proposta; o status HTTP continua sendo o identificador estável.
- [Specs com "objetivo" na prosa e "meta" nas aspas] → regra escrita no requisito "Nome do módulo nas telas".

## Migration Plan

Sem migração de dados. Backend, web e MCP podem subir em qualquer ordem. Reverter é desfazer o deploy: `/metas` deixaria de existir e cairia em `/tarefas` pela rota curinga.
