# Tasks

## 1. Backend

- [x] 1.1 Subir `app.rate-limit.requests-per-minute` para 20 em `backend/src/main/resources/application.yml` e atualizar o comentário; verificar com `mvn test -Dtest='AuthRateLimit*,IpRateLimiterTest'` verde.
- [x] 1.2 Em `AuthRateLimitFilterTest`, adicionar cenários do limite de 20: `deveAceitar20EBloquearA21ComLimiteDeProducao` (429 + título "Muitas tentativas", estado do limiter sem avanço) e IP real por XFF com gateway ao final; verificar que passam.
- [x] 1.3 Em `AuthRateLimitIT`, garantir os cenários de 429 (`status` + `$.title`) e de não limitar refresh/GET; verificar com `mvn test -Dtest=AuthRateLimitIT`.

## 2. Nginx

- [x] 2.1 Em `frontend/frontend-web/nginx.conf`, adicionar `set_real_ip_from 172.16.0.0/12;` e `real_ip_header X-Real-IP;`; verificar com `docker run --rm -v ...nginx.conf nginx -t` (ou `nginx -t` na imagem).
- [x] 2.2 Trocar `limit_req zone=auth_abuse;` por `limit_req zone=auth_abuse burst=10 nodelay;` em `/usuarios` e `/auth/login`; verificar que `nginx -t` passa.
- [x] 2.3 Atualizar o comentário da zona (chave = IP real via X-Real-IP, 5r/min + burst 10) e citar o limite do backend (20/min); verificar a leitura do comentário.

## 3. Verificação integrada

- [x] 3.1 Subir `docker compose up -d --build frontend backend` e, com `curl` e `X-Real-IP` distintos vindos da rede Docker, verificar: IP B passa após IP A esgotar; 15 POST seguidos do mesmo IP dão 429 só após a rajada (feito local: 11×401, depois 429; IP B passa).
- [x] 3.2 Rodar `cd backend && mvn test` e confirmar JaCoCo acima do mínimo.

## Workflow follow-up

- Em produção: confirmar a faixa da rede Docker (`docker network inspect`), ajustar `set_real_ip_from` se preciso, fazer rebuild do frontend e repetir o teste dos 7 logins seguidos.
- Comentar na #145 o resultado e arquivar a change.
