# Proposal

## Why

O rate limit de `POST /auth/login` e `POST /usuarios` no Nginx do container usa o IP do gateway Docker como chave, igual para todos os usuários, e não tem `burst` (5r/min = 1 req a cada 12 s). Na prática, uma pessoa errando a senha, ou dois logins no mesmo minuto, recebem 429, e um `curl` em loop bloqueia login e cadastro de todos. Bloqueador de go-live (issue #145, follow-up de #33).

## What Changes

- Nginx do container passa a derivar o IP do cliente de `X-Real-IP` (enviado pelo Nginx do host) quando a origem é a rede Docker.
- `limit_req` de `/auth/login` e `/usuarios` ganha `burst=10 nodelay`.
- Limite do backend (`app.rate-limit.requests-per-minute`) sobe de 5 para 20, acima do máximo de 16 req/min que o Nginx deixa passar, para não dar 429 antes dele.
- Comentários de `nginx.conf` atualizados (valores e chave do limite); testes ajustados/ampliados.

Fora de escopo: trocar o limitador de janela fixa do backend por token bucket; restringir quem alcança `8080`/`9080` diretamente.

## Capabilities

### New Capabilities
- `auth-rate-limit`: limite de tentativas por IP real do cliente em login e cadastro, nas camadas Nginx e backend.

### Modified Capabilities

## Impact

- `frontend/frontend-web/nginx.conf` (exige rebuild da imagem do frontend em produção).
- `backend/src/main/resources/application.yml`.
- `backend/src/test/java/.../config/ratelimit/*` e, se couber, teste do `nginx.conf`.
- Risco: a faixa Docker real em produção precisa ser confirmada; se `/auth/login` ou o `9080` forem alcançáveis direto, `X-Real-IP`/`X-Forwarded-For` são forjáveis e o limite é burlável.
