# Roadmap de Produto e Plano 30/60/90 Dias — Controle de Rotina

**Data:** 24 de dezembro de 2026  
**Responsáveis:** Product Owner (PO) + Analista de Mercado | Controle de Rotina

> **Nota sobre estimativas:** Como a capacidade semanal de desenvolvimento disponível não foi informada, todas as estimativas de complexidade são **relativas** (`Baixa`, `Média`, `Alta`), evitando prazos artificiais.

---

## Etapa 1 — Preparação para Produção (Confiabilidade, Segurança e Base Legal)
*Objetivo: eliminar todos os bloqueadores técnicos e jurídicos para receber os primeiros 30–50 usuários reais em beta fechado com segurança.*

### 1.1. Estabilização Crítica da Web (Error Boundary `#234` + Fix Hábitos `#274`)
- **Descrição:** Implementar Error Boundary por rota no React com tela de recuperação e registro do erro, e corrigir a ausência de ação para iniciar/registrar hábitos não baseados em tempo na web.
- **Problema resolvido:** Tela branca em falhas inesperadas de UI e fluxo quebrado na tela de hábitos.
- **Justificativa:** Primeira impressão quebrada gera abandono definitivo em menos de 1 minuto.
- **Valor para o usuário:** Aplicativo resiliente e hábitos utilizáveis ponta a ponta.
- **Impacto comercial esperado:** Redução de abandono técnico imediato no primeiro acesso.
- **Prioridade:** Crítica (P0).
- **Complexidade estimada:** Baixa.
- **Dependências:** Nenhuma.
- **Critérios de aceitação:** (1) Erro forçado em uma rota mantém navbar funcional e limpa ao trocar de rota; (2) Hábito não temporal pode ser iniciado/concluído normalmente na web; (3) Testes automatizados cobrem ambos.
- **Forma de validação:** Testes unitários/componente (Vitest) + teste manual em produção.

### 1.2. Verificação de E-mail no Cadastro (`#236`) + Gestão de Sessões (`#237`) + Validação Resend
- **Descrição:** Enviar link de confirmação de uso único com expiração no cadastro, validar envio real via Resend com DNS (SPF/DKIM) e adicionar listagem/revogação de sessões ativas em Perfil → Segurança.
- **Problema resolvido:** Cadastro com e-mail alheio ou com erro de digitação (impedindo recuperação de senha) e impossibilidade de encerrar sessões em dispositivos perdidos.
- **Justificativa:** Requisito básico de segurança para qualquer SaaS aberto ao público.
- **Valor para o usuário:** Conta protegida e recuperação de acesso garantida.
- **Impacto comercial esperado:** Redução de chamados de suporte por conta perdida e maior confiança para conectar Google/GitHub/Notion.
- **Prioridade:** Crítica (P0).
- **Complexidade estimada:** Média.
- **Dependências:** Domínio configurado com SPF/DKIM no Resend.
- **Critérios de aceitação:** (1) Token de verificação expira e é de uso único; (2) Contas já existentes não são bloqueadas; (3) Usuário consegue ver e encerrar sessões ativas; (4) E-mail chega na caixa de entrada (Gmail/Outlook) sem cair em spam.
- **Forma de validação:** Testes de integração backend + teste prático com 3 provedores de e-mail reais.

### 1.3. Validação Operacional na VPS (Backup, Restore, HTTPS e Observabilidade)
- **Descrição:** Auditar a VPS ao vivo: confirmar timer do backup diário no Google Drive, executar 1 restore real em ambiente isolado, checar HTTPS/HSTS e confirmar regras Prometheus carregadas no `vps-infra`.
- **Problema resolvido:** Risco de perda irreversível de dados de usuários reais por backup não ativado.
- **Justificativa:** `backup-restore.md` alerta que o workflow não ativa o timer automaticamente.
- **Valor para o usuário:** Garantia de que seus planos, tarefas e histórico não serão perdidos.
- **Impacto comercial esperado:** Mitigação de risco reputacional catastrófico.
- **Prioridade:** Crítica (P0).
- **Complexidade estimada:** Baixa.
- **Dependências:** Acesso à VPS de produção.
- **Critérios de aceitação:** (1) Dump recente confirmado no Google Drive; (2) `restore.sh` executado com sucesso em banco de teste; (3) Alertas Prometheus visíveis em `/rules`.
- **Forma de validação:** Registro de evidência operacional (checklist assinado).

### 1.4. Atualização Jurídica/LGPD + Central de Ajuda (`#273`) e Canal de Suporte
- **Descrição:** Atualizar `TermosPage.tsx` (incluir Slack, Notion, MCP, identificação do responsável) e `PrivacidadePage.tsx` (Resend, MCP, retenção de 15 dias em backups, contato do Encarregado/DPO), testar exclusão completa de conta LGPD e publicar páginas de ajuda + link de suporte/feedback.
- **Problema resolvido:** Risco legal/LGPD e usuários perdidos sem saber usar o motor de planejamento.
- **Justificativa:** Termos atuais estão defasados em relação às últimas entregas de dezembro/2026.
- **Valor para o usuário:** Transparência legal e autoatendimento rápido.
- **Impacto comercial esperado:** Base legal pronta para monetização futura e menor churn por dúvida.
- **Prioridade:** Alta (P1).
- **Complexidade estimada:** Baixa.
- **Dependências:** Definição de e-mail oficial de suporte/privacidade.
- **Critérios de aceitação:** (1) Termos e Privacidade refletem 100% das integrações do código; (2) Exclusão de conta remove dados em cascata sem erro; (3) Ajuda acessível pelo menu principal.
- **Forma de validação:** Revisão documental + teste E2E de exclusão de conta.

---

## Etapa 2 — MVP Comercial (Ativação, Retenção Inicial e Validação de Receita)
*Objetivo: conquistar os primeiros 100–300 usuários reais no Brasil, atingir retenção consistente e validar disposição de pagamento antes de codar billing pesado.*

### 2.1. Landing Page + Onboarding Guiado (< 3 min até o 1º Plano Aprovado)
- **Descrição:** Criar página pública apresentando o diferencial ("Lista → Capacidade → Plano Aprovado") e evoluir `OnboardingChecklist.tsx` com setup rápido de capacidade, 2–3 tarefas de exemplo opcionais e simplificação progressiva do menu inicial.
- **Problema resolvido:** Visitantes caem direto em tela de login e abandonam uma interface complexa e vazia.
- **Justificativa:** O valor do Rotina só fica óbvio quando o usuário vê seu primeiro plano gerado.
- **Valor para o usuário:** Clareza imediata do benefício em menos de 3 minutos.
- **Impacto comercial esperado:** Aumento direto na taxa de conversão visitante → conta ativada.
- **Prioridade:** Crítica (P0).
- **Complexidade estimada:** Média.
- **Dependências:** Etapa 1 concluída.
- **Critérios de aceitação:** (1) Landing responsiva com CTA claro e preços/status transparentes; (2) Novo usuário consegue gerar e aprovar o 1º plano em <= 3 minutos.
- **Forma de validação:** Teste de usabilidade com 5 usuários reais + funil de ativação (meta: >= 50% dos cadastros aprovam o 1º plano).

### 2.2. Instrumentação Básica de Produto (Funil de Ativação e Retenção)
- **Descrição:** Medir eventos essenciais anonimizados/agregados (cadastro, 1º plano gerado, 1º plano aprovado, 1º bloco concluído, integração conectada, retorno D1/D7/D30), respeitando a Política de Privacidade.
- **Problema resolvido:** Decisões de produto e monetização tomadas no escuro.
- **Justificativa:** `PRODUCT.md` confirma ausência total de métricas hoje.
- **Valor para o usuário:** Indireto (permite corrigir pontos reais de abandono).
- **Impacto comercial esperado:** Base empírica para decidir o que cobrar no Pro.
- **Prioridade:** Alta (P1).
- **Complexidade estimada:** Baixa-Média.
- **Dependências:** Atualização da Política de Privacidade.
- **Critérios de aceitação:** Painel simples exibindo taxas de ativação e retenção semanal sem coletar conteúdo sensível das tarefas.
- **Forma de validação:** Conferência de eventos gerados em sessão de teste real.

### 2.3. Explicabilidade do Plano (`#231`) + Canal de Retorno Diário (`#227` E-mail ou `#228` PWA)
- **Descrição:** Mostrar em cada bloco por que ele foi alocado naquele dia (prazo, prioridade, janela, capacidade restante) e implementar resumo matinal por e-mail (`#227`, reutilizando Resend já integrado) e/ou PWA instalável com lembretes (`#228`).
- **Problema resolvido:** Desconfiança no algoritmo e esquecimento de abrir o app a partir do 3º dia.
- **Justificativa:** Retenção D7/D30 é o maior gargalo de apps de rotina.
- **Valor para o usuário:** Entende o raciocínio do plano e recebe seu dia pronto toda manhã.
- **Impacto comercial esperado:** Aumento de retenção D7 e D30 (pré-requisito para assinatura).
- **Prioridade:** Alta (P1).
- **Complexidade estimada:** Média.
- **Dependências:** Resend validado em produção (item 1.2).
- **Critérios de aceitação:** (1) Tooltip/detalhe no bloco explica critérios de alocação; (2) Usuário opt-in recebe resumo diário no horário configurado com link de descadastro em 1 clique.
- **Forma de validação:** Comparação de retenção D7 entre usuários com e sem resumo ativo.

### 2.4. Experimentos de Validação de Pagamento (Fake Door Pro + Passe Fundador)
- **Descrição:** Executar os experimentos da `monetization-strategy.md` (entrevistas Van Westendorp, página/CTA de interesse no Rotina Pro em R$ e oferta limitada de 30 Passes Fundadores via Pix).
- **Problema resolvido:** Risco de investir semanas em billing para um preço ou pacote que ninguém compra.
- **Justificativa:** Validar disposição de pagamento com dinheiro real antes de construir infraestrutura complexa de cobrança.
- **Valor para o usuário:** *Early adopters* garantem condição especial vitalícia/estendida.
- **Impacto comercial esperado:** Primeiros reais faturados e definição empírica do preço Pro.
- **Prioridade:** Alta (P1).
- **Complexidade estimada:** Baixa.
- **Dependências:** Mínimo de 30–50 usuários ativos em beta.
- **Critérios de aceitação:** Pelo menos 15 entrevistas respondidas + medição da taxa de cliques no CTA Pro + resultado real da pré-venda de Fundadores.
- **Forma de validação:** >= 8% de interesse no CTA Pro entre ativos D7+ e >= 10 passes vendidos fora do círculo íntimo.

---

## Etapa 3 — Crescimento (Monetização Real, Retenção e Migração sem Fricção)
*Objetivo: ativar receita recorrente (MRR), reduzir atrito de migração de concorrentes e aprofundar o hábito diário de execução.*

### 3.1. Infraestrutura de Planos/Tiers e Billing (Assinatura Mensal/Anual em R$)
- **Descrição:** Adicionar `tier` (`FREE`, `PRO`, `FOUNDER`) em `Usuario`, integrar gateway brasileiro (Stripe Brasil, Mercado Pago ou Asaas com cartão e Pix), aplicar regras de tier exclusivamente no backend (incluindo `ROTAS_AGENTE` do MCP conforme `#271`) e oferecer cancelamento self-service + política de 7 dias (CDC).
- **Problema resolvido:** Ausência de receita recorrente automatizada.
- **Justificativa:** Somente após validação positiva na Etapa 2.4.
- **Valor para o usuário:** Upgrade e cancelamento simples, transparentes e em reais.
- **Impacto comercial esperado:** Início de MRR sustentável.
- **Prioridade:** Alta (P1 — após validação).
- **Complexidade estimada:** Média-Alta.
- **Dependências:** Item 2.4 validado; definição fiscal (MEI/Simples).
- **Critérios de aceitação:** (1) Webhooks idempotentes atualizam tier; (2) Bypass de MCP via senha fechado no backend (`#271`); (3) Cancelamento funciona sem falar com suporte.
- **Forma de validação:** Testes em sandbox do gateway + primeiras 20 assinaturas reais.

### 3.2. Modo Foco (`#230`) + Pomodoro (`#241`) + Importação CSV/Todoist (`#238`)
- **Descrição:** Tela limpa para executar o bloco atual com opção Pomodoro e importador CSV compatível com exportação do Todoist.
- **Problema resolvido:** Distração durante a execução e barreira de entrada para quem já usa Todoist/TickTick.
- **Justificativa:** Aumenta uso diário e reduz drasticamente o custo de troca.
- **Valor para o usuário:** Migra em 2 minutos e executa sem sair do app.
- **Impacto comercial esperado:** Aumento de aquisição de usuários qualificados (já habituados a pagar por produtividade).
- **Prioridade:** Média-Alta (P1/P2).
- **Complexidade estimada:** Média.
- **Dependências:** Etapa 2 concluída.
- **Critérios de aceitação:** (1) Importação de CSV do Todoist cria tarefas sem duplicar e com prévia; (2) Modo foco oculta navegação e registra tempo efetivo no bloco.
- **Forma de validação:** Taxa de conclusão de importação e aumento de minutos executados por usuário ativo.

### 3.3. Performance de Banco (`#235`) e Experiência Power User (`#229`, `#239`, `#240`)
- **Descrição:** Eliminar consultas N+1 nas listagens (`#235`) e adicionar recursos valorizados por assinantes Pro: paleta `Ctrl+K` (`#229`), ações em lote (`#239`) e modelos de tarefas com subtarefas (`#240`).
- **Problema resolvido:** Gargalos de latência com crescimento da base e lentidão operacional para usuários avançados.
- **Justificativa:** Sustenta a escala e reforça o pacote de valor do plano Pro.
- **Valor para o usuário:** App rápido e produtivo no teclado.
- **Impacto comercial esperado:** Menor churn de pagantes Pro.
- **Prioridade:** Média (P2).
- **Complexidade estimada:** Média.
- **Dependências:** Métricas reais de uso da Etapa 2.
- **Critérios de aceitação:** Redução mensurável de queries por listagem (log/teste) e adoção dos recursos por usuários Pro.
- **Forma de validação:** Benchmark antes/depois + telemetria de uso.

---

## Etapa 4 — Evolução e Diferenciação (Ecossistema Mobile, Captura Rápida e Expansão)
*Objetivo: consolidar barreiras competitivas no Brasil após atingir tração e receita recorrente.*

### 4.1. Publicação Oficial na Google Play + Widget Android (`#244`) + Leitura Offline (`#245`)
- **Descrição:** Publicar o app Android na Google Play Store, entregar widget com o plano de hoje e cache local de leitura offline.
- **Problema resolvido:** Instalação manual via APK impede adoção em massa no mobile; sem offline/widget o uso fora do desktop cai.
- **Justificativa:** Brasil é majoritariamente Android; widget aumenta muito a abertura diária.
- **Valor para o usuário:** Plano do dia visível na tela inicial do celular mesmo sem sinal.
- **Impacto comercial esperado:** Novo canal orgânico de aquisição (busca na Play Store) e maior retenção D30.
- **Prioridade:** Média (P2).
- **Complexidade estimada:** Média-Alta.
- **Dependências:** Conta Google Play Developer + paridade mobile decidida (`#246`).
- **Critérios de aceitação:** App aprovado na Play Store, widget atualizado e visualização do plano funcionando em modo avião.
- **Forma de validação:** Instalações orgânicas, nota na loja (>= 4,3) e retenção mobile.

### 4.2. Captura Rápida via Telegram (`#247`) e Parcerias com Criadores/Comunidades
- **Descrição:** Bot do Telegram para capturar tarefas com duração/prazo e consultar o plano do dia, aliado a programas de indicação/cupons para criadores de conteúdo de tecnologia e estudos no Brasil.
- **Problema resolvido:** Fricção de abrir o app só para anotar uma tarefa rápida e dependência exclusiva de aquisição manual do fundador.
- **Justificativa:** Mensageiros dominam a rotina brasileira; modelos compartilháveis (`#240`) viabilizam parcerias educacionais.
- **Valor para o usuário:** Captura em 5 segundos de qualquer lugar.
- **Impacto comercial esperado:** Novo vetor de crescimento orgânico e diferencial exclusivo no Pro.
- **Prioridade:** Média-Baixa (P2/P3).
- **Complexidade estimada:** Média.
- **Dependências:** Plano Pro ativo (Etapa 3.1).
- **Critérios de aceitação:** Mensagem enviada ao bot cria tarefa vinculada à conta em < 5s e comando `/hoje` devolve o plano aprovado.
- **Forma de validação:** % de assinantes Pro que conectam o bot e novos cadastros via links de parceiros.

---

## Plano de Ação — Próximos 30, 60 e 90 Dias

### Dias 1 a 30 — Fechar Bloqueadores e Lançar Beta Fechado (30–50 usuários)
- **Semana 1–2:** Corrigir `#274` (hábitos), implementar `#234` (Error Boundary), `#236` (verificação de e-mail) + validar Resend DNS, auditar VPS (backup/restore/Prometheus) e atualizar `TermosPage`/`PrivacidadePage`.
- **Semana 3:** Publicar página de ajuda básica (`#273`), canal de feedback, telemetria mínima de funil e Landing Page enxuta.
- **Semana 4:** Convidar os primeiros 30–50 usuários do nicho beachhead (devs/tech/estudantes de TI no Brasil) via TabNews, r/brdev, LinkedIn e rede próxima. Acompanhar de perto a ativação até o 1º plano aprovado.

### Dias 31 a 60 — Corrigir Fricções de Retenção e Validar Disposição de Pagamento
- **Semana 5–6:** Melhorar onboarding com base nas gravações/feedbacks reais; entregar explicabilidade do plano (`#231`) e resumo diário por e-mail (`#227`) ou PWA (`#228`).
- **Semana 7:** Rodar entrevistas Van Westendorp com usuários D14+ e ativar teste *Fake Door* do plano Pro.
- **Semana 8:** Lançar oferta limitada de 30 Passes Fundadores (Pix) para provar disposição real de pagamento. Decidir Go/No-Go do billing automatizado com base nos resultados.

### Dias 61 a 90 — Lançamento Comercial Público (MVP de Receita)
- **Semana 9–10:** Se validado, implementar `tier` no backend (`#271` seguro) + integração com gateway brasileiro (mensal/anual em R$) + importação CSV/Todoist (`#238`) + Modo Foco (`#230`).
- **Semana 11:** Rodar auditoria N+1 (`#235`) e testes de carga leves na VPS.
- **Semana 12:** Lançamento público no Brasil (TabNews, Product Hunt/comunidades tech BR, vídeos curtos mostrando "Lista → Plano Automático em 30s" comparando com ferramentas de US$ 29/mês).
