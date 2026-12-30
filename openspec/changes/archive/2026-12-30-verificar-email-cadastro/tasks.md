## 1. Banco e domínio

- [x] 1.1 Criar `V51__verificacao_email.sql` (coluna `usuario.email_verificado_em`; tabela `email_verificacao_token` com FK em cascata, hash único e índice `(usuario_id, created_at)`); conferir antes se `V51` segue livre
- [x] 1.2 Criar entidade e repositório do token (consumo atômico, invalidar pendentes, contar envios desde um instante, apagar antigos) e os métodos em `Usuario`

## 2. Backend

- [x] 2.1 `EnviadorEmail.enviarVerificacaoEmail` nas implementações Log e Resend, `EmailProperties.linkVerificacao`, evento e listener `AFTER_COMMIT`, com testes
- [x] 2.2 `EmailVerificacaoService` (enviar, reenviar, confirmar, limites) com testes de `Clock` fixo nos limites de 24 h e 60 s
- [x] 2.3 `POST /auth/email/confirmar` e `POST /me/email/verificacao`, exceções no `ApiExceptionHandler`, `permitAll` só para a confirmação
- [x] 2.4 Enviar no cadastro e na troca de e-mail; na troca, invalidar tokens de confirmação e de redefinição de senha
- [x] 2.5 Redefinição de senha confirma o e-mail; `409` ao ligar o resumo sem confirmação
- [x] 2.6 `emailVerificado` em `UsuarioResponse`, data no `ExportResponse`, limpeza no `RefreshTokenLimpezaJob`
- [x] 2.7 Incluir a confirmação no `AuthRateLimitFilter`
- [x] 2.8 ITs dos cenários das specs (inclui agente MCP 403, reuso, endereço antigo, conta existente) e exclusão de conta apagando os tokens

## 3. Contrato e proxy

- [x] 3.1 Regenerar `contract/openapi.json` e os `schema.d.ts` (web e MCP); rodar o `ContratoModelosTest` do mobile
- [x] 3.2 `location = /auth/email/confirmar` com `limit_req` no `nginx.conf` e atualizar `API_PROXY.md`

## 4. Web

- [x] 4.1 `confirmarEmail` e `reenviarVerificacao` nas APIs, com a matriz de erros padrão
- [x] 4.2 Página `/confirmar-email` (rota, título do documento) com testes
- [x] 4.3 Aviso no `AppShell` com reenviar, corrigir e dispensar, com testes
- [x] 4.4 Controle do resumo em `/perfil/conta` indisponível sem confirmação, com testes; ajustar fixtures com `emailVerificado`

## 5. Verificação

- [x] 5.1 Rodar `mvn test`, `npm run test:coverage`, `npm run build`, MCP e mobile; elevar os limites de cobertura se o piso subir
- [x] 5.2 Subir a stack e percorrer: cadastro, link no log, confirmação, reenvio, troca de e-mail e resumo; conferir o E2E
- [x] 5.3 Atualizar o README/ambiente local com a confirmação de e-mail
