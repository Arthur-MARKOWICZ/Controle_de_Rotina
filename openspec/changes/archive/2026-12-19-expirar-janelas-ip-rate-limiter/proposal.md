# Proposal

## Why

O `IpRateLimiter` guarda uma janela por IP em um `ConcurrentHashMap` que só recebe entradas: nenhuma é removida depois que a janela vence, então a memória cresce sem limite (issue #159). O code-review mostrou dois agravantes: mesmo com expiração, um atacante pode encher o mapa dentro de uma janela, e a chave do limite vem do primeiro `X-Forwarded-For`, que o cliente controla — variar o cabeçalho a cada requisição burla o limite e também infla o mapa.

## What Changes

- Janelas vencidas são descartadas por uma varredura disparada por tempo (no máximo 1 por segundo), em vez de por contagem de chamadas.
- A chave do limite deixa de usar `X-Forwarded-For`: usa `X-Real-IP` (que o Nginx do projeto sobrescreve) apenas de proxy confiável (configurável) e se for IP válido, em forma canônica (sem zona, IPv6 por /64); caso contrário usa o endereço da conexão.
- Testes: concorrência real, sem acoplamento a contagem exata de chamadas.

## Capabilities

### New Capabilities

### Modified Capabilities
- `auth-rate-limit`: estado em memória descartado após a janela e chave do limite controlada pelo servidor.

## Impact

- Código: `IpRateLimiter.java`, `AuthRateLimitFilter.java` (`config/ratelimit`).
- Testes: `IpRateLimiterTest`, `AuthRateLimitFilterTest`, `AuthRateLimitIT`.
- Config/infra: `application.yml` (`trusted-proxies`), `docker-compose.yml` (bind da 8080 em `${BACKEND_BIND_ADDRESS:-127.0.0.1}`), `API_PROXY.md` e `mobile/README.md`. Sem mudança de API/OpenAPI, proxy do front nem dependências. **Comportamento:** cliente que enviava `X-Forwarded-For` direto ao backend deixa de ter esse valor contado; em produção o `X-Real-IP` do Nginx já é a fonte correta.
