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

---

## Revisões de 24/12/2026 — Consolidação após a nova pesquisa de mercado

**Contexto das revisões:** A pesquisa de mercado foi refeita em 24/12/2026 (`docs/product/market-research.md`) com fontes consultadas no mesmo dia. O Arthur aprovou revisar `monetization-strategy.md`, `business-strategy.md` e este registro para consolidar tudo no PR `#286` (`docs/product-strategy`). As revisões abaixo foram alinhadas entre o **Analista de Mercado** e o **PO**. O histórico anterior (DEC-001 a DEC-006) foi mantido intacto.

**Issues referenciadas:** `#281` (links de Privacidade e Termos no cadastro/login), `#282` (backup criptografado), `#283` (licença), `#284` (ICP e posicionamento), `#285` (métricas de ativação e retenção), além de `#271` (cobrança), `#238` (importação CSV/Todoist), `#234` (error boundary), `#274` (bug em hábitos que não são de tempo) e `#231` (explicação dos blocos).

### REV-001 — Revisão da DEC-001 (Posicionamento)
- **Data:** 24/12/2026
- **Status:** Aprovada pelo Arthur (24/12/2026)
- **O que muda:** Mantém a decisão de **não** posicionar o Rotina como app de hábitos, mas **retira qualquer leitura de "vazio competitivo no Brasil"** e restringe a alternativa (C) a um espaço mais específico: **planejamento automático unificado da rotina (trabalho + estudo + projetos + hábitos)**, com integrações de trabalho (Google Calendar, GitHub, Notion, Slack, iCal, MCP), propostas de replanejamento com aprovação explícita e preço em reais.
- **Por quê:** A pesquisa mostrou concorrência relevante em português e em reais, inclusive com planejamento automático.
- **Evidências:**
  - **[Fato verificado]** Planejadores brasileiros de estudo geram planos a partir de disponibilidade/edital/data da prova: Estudaqui (R$ 19,90/mês ou R$ 99,90/ano), Estudei (R$ 197,90/ano), AprovAÇÃO (R$ 9,90/mês ou R$ 87/ano), Planeja Aqui (básico R$ 150/ano).
  - **[Fato verificado]** Structured Pro (R$ 14,90–14,99/mês; R$ 39,99–49,99/ano; R$ 149,90 vitalício na App Store BR) inclui planejamento automático com IA e reprogramação de tarefas atrasadas.
  - **[Fato verificado — secundária]** Akiflow e Sunsama oferecem MCP; MCP não é exclusividade do Rotina.
  - **[Interpretação]** A justificativa original de "faixa de preço 3x–5x maior" não tem base, porque não há disposição de pagamento medida para o Rotina.
- **Impacto:** `business-strategy.md` reescrito nas seções de posicionamento; `#284` formaliza o posicionamento revisado em `PRODUCT.md`.
- **Notas de revisão (`#284`):** o lançamento inicial é estritamente **B2C individual**. B2B e contas compartilhadas/equipes ficam **atualmente indisponíveis, como opção futura**. Dados clínicos ou sensíveis de saúde ficam fora de escopo (LGPD).

### REV-002 — Revisão da DEC-003 (Google Calendar no Grátis vs. Pro)
- **Data:** 24/12/2026
- **Status:** Aprovada pelo Arthur (24/12/2026)
- **O que muda:** O desenho aprovado na `#284` é a **Opção B**, no lugar do trial Pro de 14 dias registrado na DEC-003. **Free:** núcleo de planejamento utilizável + **1 calendário Google somente-leitura**, para não derrubar a ativação no Dia 0. **Pro (hipótese):** sincronização completa de calendários + demais integrações técnicas avançadas (GitHub, Notion, Slack e MCP de escrita). Preços e conversão permanecem **[Hipótese]**, sujeitos aos gates de validação antes de implementar `#271`. A DEC-003 original permanece no histórico, sem reescrita.
- **Por quê:** Não há métricas de ativação, retenção ou conversão do Rotina; também não há evidência de que bloquear ou liberar o Google Calendar seja o principal gatilho de conversão. A Opção B preserva o momento de ativação (gerar e aprovar o primeiro plano com a capacidade real, inclusive com compromissos do calendário) sem antecipar cobrança.
- **Evidências:**
  - **[Fato verificado]** `PRODUCT.md` registra ausência de métricas de uso; `#285` está aberta para instrumentar ativação e retenção.
  - **[Fato verificado]** `#281` está aberta (links de Privacidade e Termos no cadastro/login), pré-requisito de transparência antes de beta com usuários externos.
  - **[Fato verificado — secundária]** RevenueCat 2026: paywalls rígidos convertem mais que freemium no início (10,7% vs 2,1%), com retenção de um ano semelhante. **[Interpretação]** Não decide o caso, mas mostra que o desenho do plano grátis deve ser testado.
  - **[Fato verificado]** Reclaim.ai tem plano gratuito com auto-agendamento; há substitutos gratuitos fortes.
- **Critério de revisão atualizado:** Observar ativação (1º plano aprovado), retenção D7/D30, uso recorrente de cada integração no beta e os gates de validação de disposição de pagamento antes de `#271`. Preços e conversão da fronteira Free vs. Pro continuam **[Hipótese]**.
- **Notas de revisão (`#284`):** B2B e contas compartilhadas/equipes ficam **atualmente indisponíveis, como opção futura** (lançamento inicial B2C individual). Dados clínicos ou sensíveis de saúde ficam fora de escopo (LGPD).

### REV-003 — Revisão da DEC-006 (Validar disposição de pagamento antes do billing)
- **Data:** 24/12/2026
- **Status:** Aprovada pelo Arthur (24/12/2026)
- **O que muda:** A decisão é mantida e detalhada. Antes de implementar cobrança (`#271`), seguir a sequência acordada com o PO:
  1. Consolidar o PR `#286`.
  2. Fechar `#284`.
  3. Resolver as travas pré-beta: `#281`, `#282`, `#285`, `#234`, `#274`, `#231`.
  4. Entregar `#238`.
  5. Só então executar o **Plano de Validação de Disposição de Pagamento**: 10–15 entrevistas fora do círculo do autor, beta fechado com métricas da `#285`, fake door e pré-venda manual, com critérios go/no-go objetivos.
  
  Play Store e iOS ficam para depois (DEC-005). A frase original "aceitam pagar R$ 19,90–24,90/mês" passa a ser lida como teste de hipótese, incluindo o ponto alternativo de R$ 14,90/mês.
- **Por quê:** A pesquisa reforça que retenção é o risco #1 e que há alternativas gratuitas e pagas acessíveis em reais.
- **Evidências:**
  - **[Fato verificado — fontes secundárias]** Retenção D30 ~20% em produtividade; churn mensal ~11,3% em apps de hábitos.
  - **[Fato verificado]** Preços em reais de TickTick (R$ 14,90/mês), Todoist (R$ 24,90/mês), Structured (R$ 14,90–14,99/mês) e planejadores de estudo brasileiros.
  - **[Fato verificado]** Não existe tier nem billing no código; `#271` é caderno de ideias.
- **Impacto:** `monetization-strategy.md` passa a ter benchmarks consistentes com a pesquisa, avaliação dos modelos e o plano de validação com critérios go/no-go.
- **Notas de revisão (`#284`):** o lançamento inicial permanece **B2C individual**. B2B e contas compartilhadas/equipes ficam **atualmente indisponíveis, como opção futura**. Dados clínicos ou sensíveis de saúde ficam fora de escopo (LGPD). A validação de disposição de pagamento continua obrigatória antes de `#271`; preços e conversão seguem **[Hipótese]**.

### Nota sobre DEC-001, DEC-002, DEC-004 e DEC-005
- **DEC-001:** Aprovada pelo Arthur (24/12/2026) no âmbito da `#284`, via REV-001. O texto original da DEC-001 permanece intacto acima.
- **DEC-002:** Aprovada pelo Arthur (24/12/2026) no âmbito da `#284`; o ICP (devs, profissionais de tech e estudantes de TI no Brasil) segue como referência. Continua sendo **[Hipótese]** que esse público tenha maior disposição de pagamento. O texto original da DEC-002 permanece intacto acima.
- **DEC-004:** mantida com limite de 30–100 contas. **[Fato verificado]** Structured vitalício custa R$ 149,90 na App Store BR; a comparação anterior com "≈ R$ 550+" foi corrigida em `monetization-strategy.md`. O valor do Passe Fundador (R$ 199–299) é **[Hipótese]**.
- **DEC-005:** mantida e refletida na sequência de execução (lojas depois da validação).
