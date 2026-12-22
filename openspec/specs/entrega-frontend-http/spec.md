# entrega-frontend-http Specification

## Purpose
Garantir que o frontend seja entregue comprimido, com cache por tipo de conteúdo e com a CSP em bloqueio.

## Requirements

### Requirement: Respostas de texto são comprimidas
O Nginx do frontend SHALL responder JS, CSS, JSON e SVG com gzip quando o cliente aceitar.

#### Scenario: Asset comprimido
- **WHEN** um arquivo JS de `/assets` é pedido com `Accept-Encoding: gzip`
- **THEN** a resposta traz `Content-Encoding: gzip`

#### Scenario: Cliente sem gzip
- **WHEN** o mesmo arquivo é pedido sem `Accept-Encoding`
- **THEN** a resposta vem sem `Content-Encoding` e íntegra

### Requirement: Cache segue o tipo de conteúdo
Assets com hash em `/assets` SHALL ser cacheados como imutáveis; o HTML SHALL ser `no-cache`; a API SHALL continuar sem cache.

#### Scenario: Asset imutável
- **WHEN** um asset existente é pedido
- **THEN** `Cache-Control` contém `immutable` e `max-age=31536000`

#### Scenario: Asset inexistente
- **WHEN** um arquivo que não existe em `/assets` é pedido
- **THEN** a resposta é 404, sem `immutable` e sem o HTML da SPA

#### Scenario: HTML e API
- **WHEN** se pede `/`, uma rota da SPA ou um endpoint da API
- **THEN** o HTML traz `no-cache` e a API traz `no-store`

### Requirement: CSP é aplicada em modo de bloqueio
Os documentos HTML SHALL ser entregues com `Content-Security-Policy`, sem quebrar o fluxo principal.

#### Scenario: Fluxo principal nos dois temas
- **WHEN** o fluxo principal é percorrido no tema claro e no escuro
- **THEN** não há violação de CSP e as fontes do Google carregam

#### Scenario: Script externo não permitido
- **WHEN** a página tenta carregar um script de outra origem
- **THEN** o navegador bloqueia o carregamento
