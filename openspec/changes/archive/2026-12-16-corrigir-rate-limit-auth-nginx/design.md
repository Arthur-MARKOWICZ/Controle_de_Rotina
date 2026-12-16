# Design

## Context

Cadeia: Nginx do host (`X-Real-IP $remote_addr`, `X-Forwarded-For $remote_addr`) → Nginx do container (`limit_req zone=auth_abuse`, chave `$binary_remote_addr`) → Spring (`AuthRateLimitFilter`, chave = 1º item de `X-Forwarded-For`, janela fixa de 1 min). Dentro do container o `$remote_addr` é o gateway Docker. O backend já enxerga o IP real porque o container acrescenta o gateway ao final do XFF. Ver proposal.md.

## Goals / Non-Goals

**Goals:**
- Nginx limita por IP real, com rajada tolerada.
- Backend permanece como rede de segurança, sem 429 antes do Nginx.

**Non-Goals:**
- Token bucket no backend, limite distribuído, bloqueio por usuário/e-mail.
- Fechar acesso direto a 8080/9080 (risco anotado, fora da issue).

## Decisions

1. **`set_real_ip_from 172.16.0.0/12; real_ip_header X-Real-IP;` no `http`/`server`.** Faz `$remote_addr` e `$binary_remote_addr` virarem o IP real, sem mexer nos `proxy_set_header` (o primeiro item do XFF continua o IP real). Alternativa: chavear por `$http_x_real_ip` na zona; descartada por confiar no cabeçalho de qualquer origem, enquanto `set_real_ip_from` restringe à rede Docker.
2. **`limit_req zone=auth_abuse burst=10 nodelay;` mantendo `rate=5r/m`.** Alternativa: subir o rate para 10r/m; descartada por não dar rajada e continuar punindo erro de digitação. `nodelay` evita segurar a requisição legítima.
3. **Backend 5 → 20 req/min em `application.yml`.** O Nginx deixa passar até 16 por minuto (11 de rajada + 5 de reposição); 20 dá folga na borda da janela fixa do backend. Janela fixa mantida (YAGNI). `src/test/resources/application.yml` fica em 5 e os testes injetam o limite explícito.
4. **Sem teste automatizado do Nginx no CI.** A verificação do Nginx é manual (checklist nas tasks); os testes do backend cobrem o novo valor padrão.

## Risks / Trade-offs

- [Faixa Docker em produção pode não ser 172.16.0.0/12] → conferir `docker network inspect` no servidor antes do deploy; se for outra, ajustar o CIDR. Sem isso o limite continua um bucket único (falha segura, não aberta).
- [Alcançar 9080/8080 direto permite forjar X-Real-IP/XFF e burlar o limite] → registrado, fora do escopo; recomenda-se bind em 127.0.0.1.
- [Rajada de 10 e backend 20 afrouxam a proteção contra força bruta] → ainda ~16 tentativas/min por IP; aceitável para o MVP.
- [Rebuild obrigatório] → `docker compose up -d --build frontend`; só `restart` não aplica.
