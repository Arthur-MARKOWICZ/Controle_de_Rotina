# Design

## Context

`IpRateLimiter` (janela fixa, instância única) usa `ConcurrentHashMap<String, Window>` e só chama `compute`. `AuthRateLimitFilter.clientIp` hoje confia no primeiro `X-Forwarded-For`, depois em `X-Real-IP`, vindos de qualquer chamador. O Nginx do frontend sobrescreve `X-Real-IP` com `$remote_addr` (já resolvido pelo `set_real_ip_from`), mas `X-Forwarded-For` é `$proxy_add_x_forwarded_for` (acrescenta ao valor do cliente). A porta 8080 do backend é publicada no compose. Ver proposal.md.

## Goals / Non-Goals

**Goals:**
- Memória do limitador proporcional aos IPs ativos (expiração por tempo).
- Chave não forjável pelo cliente.
- Sem dependência nova nem thread agendada.

**Non-Goals:**
- Cache distribuído, mudar janela/limites, mudar o `nginx.conf`.
- Teto rígido de entradas (ver Decisions).

## Decisions

- **Varredura por tempo, no máximo 1 por segundo** (`AtomicLong ultimaVarredura` com CAS; constante `INTERVALO_VARREDURA`). Substitui o contador por chamadas: elimina overflow e o resíduo indefinido com pouco tráfego (a varredura ocorre na próxima chamada após 1 s). Custo O(n) uma vez por segundo. `values().removeIf` só remove o valor avaliado, então janela renovada concorrentemente é preservada (garantia do `ConcurrentHashMap`; coberta também por teste concorrente).
- **Sem teto de entradas.** Um teto exigiria política de despejo, e toda política testada perdia contadores ativos ou negava IPs novos (revisões de código). Com a chave controlada pelo servidor (abaixo) e o Nginx limitando antes, o mapa cresce só com os IPs reais vistos no último minuto, e a varredura o esvazia. Risco residual aceito: inundação por muitos IPs distintos dentro de um minuto (ex.: IPv6) infla o mapa até a próxima varredura; se virar problema, trocar por Caffeine com `maximumSize` (`shortcut:` no código).
- **Chave do cliente:** `X-Real-IP` só é usado se `getRemoteAddr()` pertencer a um proxy confiável — loopback ou CIDR de `app.rate-limit.trusted-proxies` (padrão `172.16.0.0/12`, igual ao `set_real_ip_from` do `nginx.conf`) — E o valor for IP literal válido (`InetAddress.ofLiteral`); senão `getRemoteAddr()`. O casamento CIDR usa `IpAddressMatcher` (Spring Security), com pré-validação própria do texto. Chave canônica: sem zona e IPv6 reduzido ao /64. `X-Forwarded-For` removido. `docker-compose.yml` (dev) passa a publicar a 8080 em `${BACKEND_BIND_ADDRESS:-127.0.0.1}` (como o `compose.yaml` de produção; aparelho físico usa `BACKEND_BIND_ADDRESS=0.0.0.0`, documentado em `mobile/README.md`). Alternativa descartada: `RemoteIpFilter`/`forward-headers-strategy` (escopo global).
- **Varredura sem ping-pong:** lê `ultimaVarredura` antes do `Clock` e só varre quem vencer o CAS `(lida → now)`; relógio recuando (`now < ultima`) varre uma vez e reinicia o marcador.
- **Custo da varredura:** `removeIf` sobre os IPs do último minuto, ≤ 1×/s, na thread da requisição — aceito (microssegundos a poucos ms); sem thread agendada para manter o `Clock` injetável.
- **Testes sem acoplamento ao gatilho:** avançar o `Clock` e chamar `tryAcquire`; asserções por comportamento, `size()` package-private só para o encolhimento.

## Risks / Trade-offs

- `X-Real-IP` só é aceito de loopback e dos CIDRs de `trusted-proxies`; se a 8080 for alcançável por um peer dessas redes (ex.: gateway Docker que mascara a origem — Docker Desktop/rootless —, ou a porta 5173 de dev), o cliente pode forjá-lo. O isolamento de rede é responsabilidade da infra; o bind em `127.0.0.1` por padrão reduz a exposição.
- Relógio que recua: janelas com início no futuro só expiram quando o relógio alcança; comportamento anterior à change, não corrigido aqui.
- Atrás de um proxy público (não privado) sem `X-Real-IP` confiável, todos compartilham a chave do proxy — mesmo comportamento anterior sem cabeçalho.
- `set_real_ip_from 172.16.0.0/12` do `nginx.conf` não cobre redes Docker em `10.x`/`192.168.x`; confirmar a faixa em produção (já indicado no `nginx.conf`). Fora do escopo desta change.
- Agrupar IPv6 por /64 (cliente real) pode juntar usuários de redes móveis/NAT64 num balde; aceito (limite do backend 20/min é rede de segurança atrás do Nginx).
- Gateway Docker: o Nginx do frontend chega ao backend pelo IP da rede Docker do compose (`172.16.0.0/12`). Em Docker Desktop (macOS/Windows) e Docker rootless o `remoteAddr` visto pelo backend pode ser o gateway da rede e não o IP do contêiner, e em dev a porta 5173 (Vite) fala com o backend sem Nginx; nesses casos todos os clientes caem na mesma chave (limite compartilhado, nunca bypass). Ajustar `trusted-proxies` e o `set_real_ip_from` ao ambiente real.
