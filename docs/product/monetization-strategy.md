# Estratégia de Monetização — Controle de Rotina

**Data:** 24 de dezembro de 2026  
**Responsáveis:** Analista de Mercado + Product Owner (PO) | Controle de Rotina

> **Premissa fundamental:** Hoje o Controle de Rotina não possui camada de cobrança, conceito de plano/tier no banco de dados nem base de usuários externos validada. **Não devemos implementar gateway de pagamento antes de validar retenção real e disposição de pagamento (WTP).**

---

## 1. Análise dos Modelos de Monetização (10 Critérios)

### Modelo 1 — Freemium + Assinatura Individual (Mensal e Anual) — **RECOMENDADO COMO MODELO PRINCIPAL**
1. **Funcionamento no produto:** Plano **Grátis** completo para uso pessoal essencial (tarefas, capacidade semanal, geração e aprovação de plano diário, execução com timer, XP, hábitos e calendário básico). Plano **Rotina Pro** (mensal/anual) desbloqueia automações, integrações avançadas, histórico estendido e recursos de *power user*.
2. **Público disposto a pagar:** Profissionais de tecnologia, devs, freelancers, estudantes de alta carga (concurseiros/pós) e trabalhadores remotos que usam o plano diariamente e economizam horas de organização por semana.
3. **Valor adicional entregue:** Menos trabalho manual (sincronização automática com Google Calendar/GitHub/Notion/Slack, uso completo de agentes via MCP, planejamento de longo prazo com reservas de projeto e janelas avançadas, relatórios/histórico ilimitado).
4. **Funcionalidades monetizáveis (Pro):**
   - Integrações ativas: Google Calendar (sincronização contínua + desconto automático de ocupação), GitHub sync automática + webhooks, importação contínua do Notion, resumo no Slack, feed iCal.
   - **MCP completo (escrita/planejamento por agentes de IA)** — evoluindo a ideia da Issue `#271` (Free: somente leitura/consulta limitada; Pro: todas as ferramentas de escrita e planejamento).
   - Histórico completo de execução/XP (> 30 dias) e relatórios avançados.
   - Múltiplos projetos ativos com reserva de capacidade, modelos de tarefas (`#240`) e ações em lote (`#239`).
5. **Faixa de preço sugerida em reais (BR):**
   - **Mensal:** **R$ 19,90 a R$ 24,90/mês**
   - **Anual:** **R$ 149,00 a R$ 189,00/ano** (equivalente a ~R$ 12,40–15,75/mês, desconto de ~35%)
   - **Estudante (com comprovação simples):** 40–50% de desconto (~R$ 9,90/mês ou R$ 89/ano) — **[Hipótese]** de forte conversão no Brasil.
6. **Comparação com concorrentes:**
   - Muito abaixo de Motion (~R$ 160–280/mês), Sunsama (~R$ 95–125/mês) e Reclaim (~R$ 55+/mês).
   - Competitivo frente a Todoist Pro (US$ 5–7/mês ≈ R$ 28–40/mês) e TickTick Premium (US$ 49,99/ano ≈ R$ 280/ano), oferecendo motor de planejamento automático que ambos não têm.
   - Acima de HabitNow/Mini Hábitos, o que se justifica pelo posicionamento de *assistente de planejamento*, não mero checklist.
7. **Custos envolvidos:** Gateway de pagamento no Brasil (Stripe Brasil, Mercado Pago ou Asaas: ~3,5% a 5% + taxa fixa por transação; Pix com taxa menor), infraestrutura VPS atual (custo baixo e compartilhado, escalável até centenas/milhares de usuários antes de exigir upgrade), Resend (e-mail transacional — faixa gratuita cobre início; depois planos pagos), emissão fiscal (MEI/Simples Nacional + contabilidade).
8. **Vantagens e desvantagens:**
   - *Vantagens:* Receita recorrente previsível (MRR/ARR); plano grátis atua como motor de aquisição orgânica sem exigir cartão; alinha receita ao valor contínuo das integrações.
   - *Desvantagens:* Exige retenção consistente (D30+); se o free for generoso demais, conversão pode ficar abaixo de 2–3%; se for restritivo demais, mata o boca a boca.
9. **Complexidade de implementação:** **Média** (adicionar coluna `plano`/`tier` em `Usuario`, integração com webhooks do gateway, middleware de autorização por tier no backend — conforme nota técnica da Issue `#271`, e tela de assinatura/cancelamento self-service).
10. **Potencial de receita e escalabilidade:** **Alto.** **[Estimativa ilustrativa]:** 500 usuários pagantes no anual médio de R$ 15/mês geram ~R$ 7.500/mês (~R$ 90 mil/ano) com custo de servidor muito baixo (motor determinístico, sem custo variável de LLM por usuário).

---

### Modelo 2 — Passe Fundador / Compra Única Limitada ("Founder's Pass") — **RECOMENDADO COMO VALIDAÇÃO INICIAL**
1. **Funcionamento:** Oferta limitada (ex.: primeiros 100 usuários) de acesso vitalício ou 2 anos de Pro por pagamento único (Pix/cartão) durante o lançamento comercial.
2. **Público pagante:** *Early adopters* brasileiros (devs, entusiastas de produtividade) que têm aversão a novas assinaturas mensais.
3. **Valor adicional:** Acesso antecipado a todas as integrações Pro + canal direto com o criador + trava de preço.
4. **Funcionalidades monetizáveis:** Todo o pacote Pro inicial (integrações + MCP + histórico).
5. **Faixa de preço em R$:** **R$ 199 a R$ 299** (pagamento único, idealmente via Pix).
6. **Comparação:** Muito abaixo do Structured Lifetime (US$ 99,99 ≈ R$ 550+).
7. **Custos:** Praticamente zero custo variável extra (motor determinístico); atenção apenas a não prometer recursos futuros com custo variável de IA sem limite.
8. **Vantagens e desvantagens:** *Vantagem:* valida WTP imediatamente e gera caixa inicial rápido. *Desvantagem:* não gera receita recorrente de longo prazo; precisa ser estritamente limitado em quantidade.
9. **Complexidade:** **Baixa** (checkout simples + flag de conta fundadora).
10. **Potencial e escalabilidade:** **Baixo-Médio** (ótimo para validar e financiar os primeiros meses, não para sustentar o negócio sozinho).

---

### Modelo 3 — Add-ons / Integrações Pagas Avulsas (ex.: apenas MCP ou apenas Pack Dev)
1. **Funcionamento:** Cobrar separado por integrações específicas (ex.: R$ 9,90/mês pelo pacote GitHub + MCP).
2. **Público pagante:** Devs que usam agentes de IA e GitHub.
3. **Valor adicional:** Pagar só pelo que usa.
4. **Funcionalidades:** MCP escrita, GitHub sync, Notion sync, Slack.
5. **Faixa de preço:** R$ 7,90–12,90/mês por módulo.
6. **Comparação:** Pouco usual em produtividade pessoal; maioria agrupa em um único plano Pro (Todoist, TickTick, Sunsama).
7. **Custos:** Mesmo custo de gateway, porém com tíquete médio menor (taxa fixa pesa mais).
8. **Vantagens e desvantagens:** *Desvantagem forte:* aumenta complexidade de código, UX e precificação para ganhar menos por usuário.
9. **Complexidade:** **Média-Alta** (matriz de permissões granular).
10. **Potencial:** **Baixo.** Recomendação: **não fragmentar**; agrupar no plano Pro.

---

### Modelo 4 — Planos Familiares ou Compartilhados
1. **Funcionamento:** 2 a 5 contas com desconto conjunto ou compartilhamento de rotinas/compromissos familiares.
2. **Público pagante:** Casais ou famílias que organizam tarefas domésticas.
3. **Valor adicional:** Visibilidade conjunta de agenda/rotina.
4. **Funcionalidades:** Espaços compartilhados, tarefas atribuíveis (hoje **inexistentes** no código).
5. **Faixa de preço:** R$ 34,90–49,90/mês (até 4 pessoas).
6. **Comparação:** Poucos apps de auto-planejamento oferecem plano família.
7. **Custos:** Alto custo de desenvolvimento de multi-tenancy/compartilhamento.
8. **Vantagens e desvantagens:** *Desvantagem:* exige reestruturar domínio hoje 100% individual sem demanda comprovada.
9. **Complexidade:** **Alta.**
10. **Potencial:** **Baixo no curto prazo.** Deixar para Etapa 4, apenas se usuários pedirem.

---

### Modelo 5 — Planos Empresariais / B2B ou Parcerias Educacionais
1. **Funcionamento:** Licenças em volume para empresas de tecnologia (benefício de produtividade) ou cursinhos preparatórios/faculdades/mentorias de concurso (turmas com modelos de rotina).
2. **Público pagante:** Escolas de programação, mentorias de concurso/carreira, pequenas equipes de TI.
3. **Valor adicional:** Painel simples de licenças + modelos de planos/tarefas prontos.
4. **Funcionalidades:** Códigos de ativação em lote + templates compartilháveis (`#240`).
5. **Faixa de preço:** R$ 8 a R$ 15/aluno/mês em lotes (ou comissão de afiliado de 20–30% para criadores de conteúdo de estudo/tech).
6. **Comparação:** Nicho pouco explorado no Brasil por ferramentas de auto-planejamento.
7. **Custos:** Esforço comercial/vendas diretas, contrato B2B, suporte dedicado.
8. **Vantagens e desvantagens:** *Vantagem:* reduz CAC individual se fechar parceria com criadores/cursinhos. *Desvantagem:* ciclo de venda mais lento; exige produto B2C já impecável antes.
9. **Complexidade:** **Média** (para parcerias/cupons) a **Alta** (para B2B corporativo com painel admin).
10. **Potencial:** **Médio-Alto na Etapa 3/4** (especialmente via parcerias com criadores de conteúdo tech/estudos).

---

## 2. Visão Crítica do PO: Impacto na UX e Divergência com o Analista de Mercado

> **Conflito explícito registrado entre Analista de Mercado e PO:**
>
> - **Posição do Analista de Mercado:** Sugeriu colocar a integração com **Google Calendar (desconto de compromissos)** atrás do paywall Pro desde o dia 1, por ser o recurso de maior valor percebido e maior potencial de conversão (como faz o Structured e o Reclaim em planos pagos).
> - **Posição do PO:** Discordou de bloquear 100% o Google Calendar no plano gratuito. Argumentou que o Google Calendar é o que faz o motor de planejamento parecer "mágico" para um profissional que já tem reuniões/aulas; bloquear totalmente impede o usuário de sentir o momento "aha!" antes de pagar.
> - **Decisão conjunta recomendada:** Oferecer **trial Pro completo de 14 dias sem cartão de crédito** no cadastro (ou manter espelhamento básico no Grátis) para o usuário experimentar o desconto de compromissos na prática, e cobrar no **Pro** pela **sincronização automática contínua de Google Calendar + GitHub + Notion + Slack + MCP escrita**.

**Regras inegociáveis de UX para monetização (PO):**
1. **Nunca bloquear o loop central** (criar tarefas, definir capacidade, gerar/aprovar plano e executar com timer).
2. **Nunca usar anúncios:** destrói a proposta de foco e calma do produto.
3. **Sem dark patterns:** cancelamento em 2 cliques, preço transparente em reais na página inicial, respeito explícito ao direito de arrependimento de 7 dias (CDC brasileiro).
4. **Regra técnica da Issue `#271`:** toda restrição de plano (incluindo MCP) deve ser aplicada **exclusivamente no backend**, removendo ou sujeitando ao mesmo tier os fluxos alternativos de login (`login` / `auth-login --senha`).

---

## 3. Experimentos de Validação de Disposição de Pagamento (Antes de Codar Billing)

Antes de gastar semanas integrando Stripe/Mercado Pago/Asaas, executar estes 4 experimentos de baixo custo:

1. **Entrevistas de Retenção + Van Westendorp (com os primeiros 15–20 usuários ativos após 14 dias de uso):**
   - Só perguntar sobre preço para quem já gerou e aprovou pelo menos 3 planos.
   - Fazer as 4 perguntas clássicas (barato demais / bom preço / caro mas pagaria / caro demais) para calibrar se o ponto ótimo fica em R$ 14,90, R$ 19,90 ou R$ 24,90/mês.
2. **Teste de Porta Falsa (*Fake Door*) ético em Integrações/MCP Pro:**
   - Na tela de integrações avançadas ou página "Plano Pro", exibir os recursos Pro com botão **"Quero acesso antecipado ao Pro (R$ 19,90/mês ou R$ 149/ano)"** levando a um formulário curto (e-mail + qual recurso mais importa).
   - *Meta de validação:* taxa de clique > 8% entre usuários ativos D7+ indica sinal real de demanda.
3. **Pré-venda enxuta do Passe Fundador (Pix):**
   - Oferecer 30 vagas de "Fundador" (ex.: R$ 199 único por 2 anos ou vitalício) via link de pagamento manual (sem construir sistema completo de billing ainda).
   - *Meta de validação:* vender pelo menos 10 passes para pessoas fora do círculo íntimo de amigos/família. Dinheiro no bolso vale mais do que 100 elogios.
4. **Análise de uso das integrações gratuitas no beta:**
   - Medir quais integrações (Google Calendar, GitHub, Notion, Slack, MCP) os usuários realmente conectam e mantêm ativas por 14 dias. Só monetizar o que gera uso real recorrente.
