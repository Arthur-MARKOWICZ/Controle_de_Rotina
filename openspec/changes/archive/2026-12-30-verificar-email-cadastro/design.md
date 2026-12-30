## Context

A recuperação de senha já tem as peças: `TokenOpaco` (gerar/hash), tabela de token com consumo atômico, evento `AFTER_COMMIT` + `@Async`, `EnviadorEmail` (Resend ou log), limite por IP e limpeza em `RefreshTokenLimpezaJob`. Hoje `Usuario.atualizar` já desliga o resumo quando o e-mail muda, com o comentário de que o endereço nunca é verificado.

## Goals / Non-Goals

**Goals:** saber se o endereço pertence ao usuário, dar chance de corrigir erro de digitação, não bloquear ninguém.

**Non-Goals:** bloqueio de login, expurgo de contas não confirmadas, tela no mobile, envio em lote para contas antigas.

## Decisions

1. **Estado em `usuario.email_verificado_em` (nulo = não confirmado).** A migração `V51` não preenche nada, então contas existentes nascem não confirmadas. A API expõe só o booleano `emailVerificado`; a data vai no export.
2. **Tabela própria `email_verificacao_token`** (`usuario_id` com cascata, `email`, `token_hash` único, `expires_at`, `used_at`, `created_at`). Uma coluna `tipo` na tabela de senha economizaria uma entidade, mas misturaria validades e consultas, e um erro no filtro deixaria um token de confirmação redefinir senha.
3. **O token guarda o endereço.** A confirmação só marca a conta se `token.email` ainda for o e-mail atual (usuário travado com `findByIdForUpdate`). Isso cobre a corrida com a troca de e-mail.
4. **Um `EmailVerificacaoService` em `auth`**, chamado por `UsuarioService` (cadastro e troca) e pelo reenvio. Publica evento; o listener envia após o commit. `enviarVerificacaoEmail` entra em `EnviadorEmail`.
5. **Limites contados pelas linhas de token:** 5 por 24 h em todos os envios; 60 s só no reenvio. Um intervalo de 60 s também na troca de e-mail impediria corrigir o erro de digitação logo após o cadastro. O teto protege contra usar `PUT /me` para disparar e-mail a terceiros. A limpeza diária só apaga linhas com mais de 7 dias, o que preserva a janela. Dois pedidos simultâneos são serializados pela trava na linha do usuário.
6. **Reenvio responde `429` explícito.** Quem pede está autenticado e não há enumeração a proteger, ao contrário do "esqueci a senha".
7. **Confirmação exige clique** (`POST`), para que leitores de link de e-mail não confirmem sozinhos a conta criada por outra pessoa com o endereço deles.
8. **Redefinição de senha confirma o e-mail.** A troca de e-mail passa a invalidar também os tokens de redefinição pendentes; sem isso, um link enviado ao endereço antigo confirmaria o novo.
9. **Resumo diário: trava só ao ligar.** O job não muda. Contas novas não conseguem ligar sem confirmar e a troca de e-mail já desliga, então só as contas antigas seguem recebendo sem confirmação.
10. **Aviso no web** em um componente do `AppShell` que consulta `/me` ao montar e no foco da janela, e é notificado pelas funções de `meApi` que devolvem a conta. Dispensa em `sessionStorage`, chaveada pelo e-mail.

## Risks / Trade-offs

- Resend sem domínio verificado → ninguém confirma. Mitigação: nada é bloqueado além de ligar o resumo; o envio falho vai para o log.
- Quem recebe o link sem ter criado a conta pode confirmá-la. Mitigação: texto do e-mail, clique explícito; o dono do endereço retoma a conta por "Esqueci a senha".
- Todo usuário atual verá o aviso. Mitigação: dispensável.
- Conta criada com o e-mail de outra pessoa continua existindo. Aceito: a verificação torna o fato visível, o dono recupera pelo link de senha.

## Migration Plan

`V51` é aditiva. O web antigo ignora o campo novo. Rollback é voltar a imagem; a coluna e a tabela podem ficar.

## Open Questions

Nenhuma.
