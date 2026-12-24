# Registro de Decisões Estratégicas (Decision Log) — Controle de Rotina

**Repositório:** `Arthur-MARKOWICZ/Controle_de_Rotina`  
**Última atualização:** 24 de dezembro de 2026  
**Participantes:** Product Owner (PO) | Controle de Rotina & Analista de Mercado | Controle de Rotina

> Este documento registra decisões estratégicas iniciais, alternativas descartadas e **divergências reais** entre o PO e o Analista de Mercado, para que futuras revisões não repitam debates já encerrados.

---

## DEC-001 — Posicionamento: "Planejamento Automático de Rotina" em vez de "App de Hábitos"
- **Data:** 24/12/2026
- **Status:** Recomendada (aguardando validação do fundador)
- **Contexto:** O mercado de rastreadores simples de hábitos no Brasil é dominado por apps gratuitos ou muito baratos (Loop, Mini Hábitos 1M+ downloads, HabitNow), enquanto o código do Rotina já tem um motor completo de planejamento por capacidade, prazos e janelas.
- **Alternativas consideradas:** (A) Posicionar como app de hábitos gamificado; (B) Posicionar como gerenciador de tarefas tipo Todoist; (C) Posicionar como assistente de planejamento automático acessível (alternativa brasileira a Motion/Sunsama/Reclaim).
- **Decisão:** Adotar **(C)**.
- **Justificativa:** Alinha-se ao que já é tecnicamente mais forte no código (`PRODUCT.md`: *"o plano é o produto"*) e captura uma faixa de preço 3x–5x maior sem competir diretamente contra apps gratuitos de checklist.

---

## DEC-002 — Público-Alvo Inicial (Beachhead): Profissionais Tech, Devs e Estudantes de TI no Brasil
- **Data:** 24/12/2026
- **Status:** Recomendada
- **Contexto:** O produto hoje integra nativamente GitHub, Notion, Slack, Google Calendar e MCP, e possui 12 superfícies.
- **Alternativas consideradas:** (A) Público geral de autocuidado/rotina matinal; (B) Concurseiros primeiro; (C) Devs/tech/estudantes de TI primeiro, expandindo depois para estudantes de alta carga e autônomos.
- **Decisão:** Adotar **(C)**.
- **Justificativa:** Menor atrito de adoção porque o produto já foi construído com as integrações exatas que esse público usa; maior disposição de pagamento e maior tolerância a beta web/Android.

---

## DEC-003 — Divergência PO vs. Analista de Mercado: Google Calendar no Plano Grátis vs. Pro
- **Data:** 24/12/2026
- **Status:** Recomendada (compromisso entre PO e Analista)
- **Divergência registrada:**
  - **Argumento do Analista de Mercado:** Colocar o desconto de compromissos do Google Calendar exclusivamente no plano Pro (R$ 19,90–24,90/mês) cria o gatilho de conversão mais forte, seguindo o padrão de Structured e Reclaim.
  - **Argumento do PO:** Travar 100% o Google Calendar no plano gratuito impede o usuário de vivenciar o momento "aha!" do motor de planejamento (ver suas reuniões descontadas automaticamente da capacidade), reduzindo ativação e recomendação orgânica.
- **Decisão recomendada:** Oferecer **trial Pro completo de 14 dias sem cartão de crédito** no cadastro (liberando Google Calendar, GitHub, Notion, Slack e MCP para o usuário experimentar o valor real) e, após o trial, manter o **loop central 100% gratuito** e cobrar no **Pro** pelas integrações contínuas e MCP de escrita.
- **Critério de revisão:** Se a conversão pós-trial ficar abaixo de 3% no beta, reavaliar limites de projetos ativos e histórico no plano gratuito.

---

## DEC-004 — Divergência PO vs. Analista de Mercado: Oferta de Passe Fundador (Vitalício)
- **Data:** 24/12/2026
- **Status:** Recomendada com limite rígido
- **Divergência registrada:**
  - **Argumento do Analista de Mercado:** Uma oferta limitada de Passe Fundador via Pix (R$ 199–299) vence a fadiga de assinaturas no Brasil e valida disposição de pagamento em dias, sem precisar construir gateway recorrente.
  - **Argumento do PO:** Planos vitalícios ilimitados criam passivo perpétuo de suporte e infra, e podem impedir o produto de introduzir recursos futuros com custo variável (ex.: IA).
- **Decisão recomendada:** Aprovar o Passe Fundador **estritamente limitado a 30–100 contas** e com escopo explícito (2 anos de Pro ou vitalício apenas para recursos sem custo variável de terceiros/LLM).

---

## DEC-005 — Não Validar/Lançar App iOS Nativo Antes de Validar Retenção e Receita
- **Data:** 24/12/2026
- **Status:** Recomendada
- **Contexto:** O módulo `mobile/` usa KMP/Compose com Android validado e iOS apenas estruturado.
- **Alternativas consideradas:** (A) Investir agora em iOS (conta Apple US$ 99/ano, CI macOS, revisão App Store); (B) Cobrir usuários de iPhone via **PWA responsivo (`#228`)** até existir MRR que justifique o custo de manutenção iOS.
- **Decisão:** Adotar **(B)**.
- **Justificativa:** No Brasil, Android domina o mercado mobile e o nicho beachhead (tech/devs) usa fortemente Web no desktop. Investir em iOS antes da validação comercial dispersaria engenharia sem retorno garantido.

---

## DEC-006 — Validar Disposição de Pagamento Antes de Implementar Gateway de Billing
- **Data:** 24/12/2026
- **Status:** Recomendada
- **Contexto:** Hoje não existe `tier` nem billing no código (apenas a nota exploratória `#271`).
- **Decisão:** Não codar integração completa de Stripe/Mercado Pago/Asaas na Etapa 1. Primeiro lançar beta fechado (Etapa 1/2), atingir retenção real e executar entrevistas Van Westendorp + Fake Door + pré-venda manual do Passe Fundador.
- **Justificativa:** Evita semanas de engenharia em cobrança antes de confirmar que usuários voltam no Dia 14 e aceitam pagar R$ 19,90–24,90/mês.
