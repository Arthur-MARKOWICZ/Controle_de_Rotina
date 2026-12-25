# Design

## Context

Há dois arquivos Compose na raiz. O Compose prefere `compose.yaml`, usado pelo deploy, pelo CI de E2E e pelo benchmark; `docker-compose.yml` é o local, mas só é usado se nomeado.

## Goals / Non-Goals

**Goals:** clone limpo funciona copiando e colando o README.
**Non-Goals:** mudar produção, CI ou o nome dos arquivos Compose.

## Decisions

- **`-f docker-compose.yml` nos comandos**, em vez de renomear `compose.yaml` (quebraria deploy e puxador da VPS) ou fixar `COMPOSE_FILE` no `.env` (exigiria copiar o `.env` antes, e o `.env` da VPS é outro).
- **Repasse com padrão vazio** (`${VAR:-}`) no `docker-compose.yml`, igual ao que `compose.yaml` já faz. Vazio equivale a ausente nas propriedades da API.
- **README como porta de entrada, sem duplicar:** passos curtos de GitHub App e Google para `http://localhost:5173`, com link para `docs/deploy/https-producao.md` para permissões e escopos. Detalhe de cada módulo continua no README dele.
- **E2E local contra a stack local** (`E2E_BASE_URL=http://localhost:5173`), para não exigir a rede `monitoring`. Se não passar na verificação, documentar o caminho do CI (`compose.yaml` + rede + segredo).

## Risks / Trade-offs

- Quem esquecer o `-f` ainda cai no arquivo de produção → aviso explícito no README.
- Slack só aceita redirect HTTPS e o webhook do GitHub precisa de URL pública → o README diz que não funcionam só com localhost.
- Passos em consoles externos (GitHub, Google) não são verificáveis sem contas reais → conferir contra o código e os docs de deploy.
