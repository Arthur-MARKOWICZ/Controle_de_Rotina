# Design

## Context

`EnviadorEmail` (Resend via HTTP, `LogEnviadorEmail` sem chave) só envia redefinição de senha e nunca propaga falha. `SlackResumoJob` (07:00 BRT, advisory lock, marca antes de enviar, `try/catch` por usuário) é o mesmo problema em outro canal. Os planos são gerados às 06:00 e `TarefaAtrasoJob` marca `ATRASADA` no mesmo horário.

## Goals / Non-Goals

**Goals:** ver `specs/`; reusar o molde do Slack.

**Non-Goals:** horário configurável, reenvio/fila, link de descadastro sem login, verificação de e-mail, hábitos atrasados, resumo em app/push, abstração comum entre Slack e e-mail.

## Decisions

1. **Duas colunas em `usuario`** (`V47`): `resumo_email boolean not null default false` e `resumo_email_enviado_em date`. Uma tabela própria não traz nada para um booleano.
2. **`PUT /me/resumo-email` `{"ativo": boolean}`** em vez de campo no `PUT /me`, que exige a senha atual. `UsuarioResponse` ganha `resumoEmail`. A escrita é um update direto da coluna.
3. **Job próprio** `usuario/job/ResumoEmailJob`, `0 0 7 * * *` BRT, lock próprio. Fica fora do job de planejamento, o que atende "falha no envio não derruba o planejamento". Sai cedo se `!EmailProperties.resendAtivo()`. Por usuário com a opção ligada: monta, pula se vazio, faz update condicional de `resumo_email_enviado_em` (que também exige `resumo_email = true`) e só então envia. No máximo uma mensagem. `shortcut:` sem paginação nem controle de taxa do Resend; paginar e espaçar quando os opt-ins passarem de algumas dezenas.
4. **Conteúdo**: blocos via `PlanoConsultaService.buscarPorData` (rascunho ou aprovado); atrasos via `findByUsuarioIdAndDeletedAtIsNullAndStatusIn(ATRASADA)`, ordenados por prazo, máximo 10.
5. **Envio**: novo `EnviadorEmail.enviarResumoDiario`, HTML + texto, títulos escapados com `HtmlUtils`, quebras de linha removidas; o POST ao Resend é extraído para um método privado compartilhado com a redefinição. `LogEnviadorEmail` não loga o conteúdo. Rodapé com link `<APP_BASE_URL>/perfil/conta`.
6. **Troca de e-mail desliga a opção** dentro de `Usuario.atualizar`: o endereço novo nunca é verificado, e um erro de digitação mandaria títulos de tarefas a um estranho. `atualizarMe` lê o usuário com lock: um `PUT /me/resumo-email` concorrente espera, ou é visto pela troca.
7. **Redefinir a senha desliga a opção** (`SenhaRedefinicaoService`, também com lock): é o caminho de quem é dono do endereço, que pode não ser quem criou a conta. Trocar a senha logado (`PUT /me`) não desliga.

## Risks / Trade-offs

- [O cadastro não verifica o e-mail: alguém pode criar conta com o endereço de outra pessoa e ligar o resumo] → aceito nesta versão; o conteúdo é do próprio criador e o dono do endereço pode redefinir a senha, o que desliga o resumo e revoga as sessões. O access token já emitido vale até expirar e ainda pode religar. Verificação de e-mail seria outra change.
- [Sem `RESEND_API_KEY` ou domínio verificado em produção, a opção liga e nada chega] → conferir no deploy (tarefa 4.3).
- [Falha transitória perde o dia] → aceito, como no Slack.
- [Geração das 06:00 passar de 07:00] → o e-mail sai só com atrasos ou não sai; improvável no volume atual.

## Migration Plan

Migração aditiva; rollback pela imagem anterior, colunas ficam sem uso.
