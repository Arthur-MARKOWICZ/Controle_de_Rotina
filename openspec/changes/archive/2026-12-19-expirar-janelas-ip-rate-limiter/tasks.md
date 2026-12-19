# Tasks

## 1. IpRateLimiter

- [x] 1.1 Varredura por tempo (≤ 1/s, CAS em `AtomicLong`) removendo janelas vencidas
- [x] 1.2 Teto `MAX_CHAVES` (package-private, 10_000)
- [x] 1.3 Remover o contador `AtomicInteger`/`VARREDURA_A_CADA`
- [x] 1.4 Trocar o fail-closed por despejo: com o teto cheio e chave nova, varrer vencidas e, se preciso, despejar uma entrada (iterador limitado a 32, preferindo contagem < limite); aceitar a chave nova; atualizar o `shortcut:`
- [x] 1.5 Varredura tolera relógio que recua (`now < ultimaVarredura` roda e reinicia o marcador)

## 2. AuthRateLimitFilter

- [x] 2.1 `clientIp`: ignorar `X-Forwarded-For`; `X-Real-IP` só de proxy local; senão `getRemoteAddr()`
- [x] 2.2 Validar `X-Real-IP` como IP literal (`InetAddress.ofLiteral`); inválido → `getRemoteAddr()`
- [x] 2.3 `proxyLocal` inclui IPv6 ULA (`fc00::/7`) e CGNAT (`100.64.0.0/10`); chave canônica: sem zona e IPv6 reduzido ao /64

## 3. Testes (Clock fixo)

- [x] 3.1 `IpRateLimiterTest`: descarte de vencidas, limite ativo preservado, IP descartado volta, janela renovada preservada
- [x] 3.2 `IpRateLimiterTest`: reescrever os testes do teto: IP novo aceito com teto cheio, `size()` não passa do teto (+ threads), despejo preserva IP esgotado, libera após a janela
- [x] 3.3 `IpRateLimiterTest`: teste concorrente (ajustar ao novo teto)
- [x] 3.4 `IpRateLimiterTest`: relógio que recua não trava a varredura
- [x] 3.5 `AuthRateLimitFilterTest`/`AuthRateLimitIT`: XFF forjado → 429; X-Real-IP de proxy local separa clientes; X-Real-IP de conexão pública ignorado; X-Real-IP não-IP ignorado (esgotar a chave do remoteAddr e provar o bloqueio, sem asserção `!= 429` ambígua); ULA/CGNAT reconhecidos; zona IPv6 normalizada; mesmo /64 compartilha o limite; separar em testes distintos X-Real-IP em branco e remoteAddr inválido
- [x] 3.6 `cd backend && mvn test` (jacoco ok); `openspec validate`

## 4. Correções do 3º code-review

- [x] 4.1 `RateLimitProperties`: `trustedProxies` (lista de CIDR; padrão `172.16.0.0/12`) em `application.yml`; `proxyLocal` passa a ser loopback + CIDRs configurados (remover site-local/link-local/ULA/CGNAT fixos); ajustar testes de construção
- [x] 4.2 `docker-compose.yml` (dev): publicar a 8080 em `${BACKEND_BIND_ADDRESS:-127.0.0.1}` (como o `compose.yaml`) e ajustar `mobile/README.md` para aparelho físico
- [x] 4.3 `IpRateLimiter`: nunca despejar entrada esgotada (sem esgotadas na amostra → `false` para a chave nova); `remove(chave, valor)`; mesclar ramos duplicados do `compute`
- [x] 4.4 `varrerSeNecessario`: ler `ultimaVarredura` antes do `Clock`, CAS `(lida → now)`, sem ping-pong
- [x] 4.5 Testes: peer privado fora de `trusted-proxies` ignora `X-Real-IP`; CIDR configurado reconhecido; teto cheio só de esgotados → negado sem despejar esgotado; teste concorrente determinístico (relógio fixo): IP esgotado segue bloqueado sob inundação de chaves novas; remover asserções triviais; sem ping-pong
- [x] 4.6 `mvn test` completo (jacoco), `openspec validate`

## 5. Correções do 4º code-review

- [x] 5.1 `trusted-proxies` vazio usa o padrão (`172.16.0.0/12`); `Cidr.parse` exige 4 octetos no IPv4, prefixo por `\d{1,3}` e rejeita `/0`; construir/validar só quando `enabled=true`; logar WARN (limitado, sem flood) quando `X-Real-IP` válido chega de peer não confiável
- [x] 5.2 `IpRateLimiter`: entrada com janela vencida é despejável (não conta como esgotada) em `despejarUma`
- [x] 5.3 Limpeza: remover `catch UnknownHostException` morto, nome qualificado e `IllegalStateException` inalcançável; proteger `clientIp` contra `getRemoteAddr()` nulo
- [x] 5.4 Testes: lista vazia → padrão; `172.16/12`, `0.0.0.0/0`, `::/0`, `+12`, dígitos Unicode rejeitados; `enabled=false` não valida; WARN logado; vencida esgotada despejável; comentário no teste de inundação sobre amostra única esgotada
- [x] 5.5 Docs: `API_PROXY.md` (limite real 20/min e `trusted-proxies` igual ao `set_real_ip_from`); `design.md` registra risco do gateway Docker (Docker Desktop/rootless, porta 5173 em dev); `mobile/README.md` avisa que `0.0.0.0` expõe Postgres e JWT secret de dev
- [x] 5.6 `mvn test` completo (jacoco), 10× `IpRateLimiterTest`/`AuthRateLimitFilterTest`, `openspec validate`

## 6. Simplificação após o 5º code-review

> Supera as tasks 1.2, 1.4, 2.3, 3.2, 4.1 (ranges fixos), 4.3, 4.5 (teto/despejo) e 5.2 (teto/despejo, ULA/CGNAT fixos e `Cidr.parse` manual), que ficam marcadas apenas como histórico.

- [x] 6.1 `IpRateLimiter`: remover `MAX_CHAVES`, `despejarUma` e o teto; manter varredura por tempo (CAS, sem ping-pong) e `shortcut:` indicando Caffeine/`maximumSize` se a inflação por muitos IPs virar problema
- [x] 6.2 Testes: remover os de teto/despejo/concorrência de despejo; manter descarte de vencidas, limite ativo preservado, IP descartado volta, janela renovada preservada, relógio recuando, limite exato sob concorrência com varredura (Clock fixo/avançando, determinístico)
- [x] 6.3 `AuthRateLimitFilter`: trocar o `Cidr` manual por `org.springframework.security.web.util.matcher.IpAddressMatcher`, mantendo a pré-validação (4 octetos IPv4, prefixo `\d{1,3}`, rejeitar `/0`) e as mensagens com `trusted-proxies`; enxugar os testes de CIDR
- [x] 6.4 `mobile/README.md`: corrigir o aviso para não sugerir que o compose é só loopback (Postgres 5432 e frontend 5173 já são publicados em todas as interfaces; `BACKEND_BIND_ADDRESS=0.0.0.0` só afeta a 8080)
- [x] 6.5 Atualizar spec/design/proposal coerentes, `mvn test` completo (jacoco; limite só sobe, nunca desce), 10× testes de limite, `openspec validate`
- [x] 6.6 `AuthRateLimitIT`: teste de integração que prove o binding de `app.rate-limit.trusted-proxies` (YAML/propriedade) com `X-Real-IP` vindo do loopback separando clientes, e peer fora da lista ignorando `X-Real-IP`
