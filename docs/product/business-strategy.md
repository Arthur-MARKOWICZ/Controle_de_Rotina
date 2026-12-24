# Estratégia de Negócio — Controle de Rotina ("Rotina")

**Data:** 24 de dezembro de 2026 (revisão 2, mesmo dia)  
**Mercado prioritário:** Brasil  
**Responsáveis:** Product Owner (PO) + Analista de Mercado | Controle de Rotina  
**Base de evidências:** `docs/product/market-research.md` (revisão de 24/12/2026; referências citadas como [R#])

> **Legenda:** **[Fato verificado]** · **[Estimativa]** · **[Hipótese]** · **[Interpretação]** · **[Recomendação]**.

---

## 1. Posicionamento e Proposta de Valor

### 1.1. Contexto competitivo real
- **[Fato verificado]** Existem planejadores brasileiros de estudo que geram planos automáticos a partir de disponibilidade, edital e data da prova, com preços em reais: Estudaqui (R$ 19,90/mês ou R$ 99,90/ano), Estudei (R$ 197,90/ano), AprovAÇÃO (R$ 9,90/mês ou R$ 87/ano) e Planeja Aqui (básico R$ 150/ano) [R17, R21–R23, R39].
- **[Fato verificado]** O Structured Pro, com preço em reais na App Store BR (R$ 14,90–14,99/mês; R$ 39,99–49,99/ano; R$ 149,90 vitalício), inclui "planejar automaticamente com IA" e "reprogramar tarefas em atraso" [R20].
- **[Fato verificado]** Há substitutos gratuitos fortes: Google Calendar + Tasks, Loop Habit Tracker e planos gratuitos de TickTick, Todoist e Notion [R10, R12, R19, R34, R35].
- **[Interpretação]** Portanto, **não há um espaço vazio** no Brasil. O Rotina precisa disputar atenção com soluções gratuitas e com produtos pagos acessíveis em reais, e provar que faz algo melhor para um público específico.

### 1.2. Espaço defensável proposto
**[Recomendação]** Posicionar o Rotina como **planejamento automático unificado da rotina**, juntando **trabalho + estudo + projetos + hábitos** em um só plano, com:
1. **Integrações de trabalho** já implementadas: Google Calendar (desconto de compromissos da capacidade), GitHub, Notion (importação), Slack (resumo diário), feed iCal e servidor MCP.
2. **Propostas de replanejamento com aprovação explícita** ("sugerir, nunca impor").
3. **Preço em reais**, sem custo cambial/IOF das ferramentas em dólar — preço ainda **[Hipótese]**.

**[Hipótese]** Os planejadores de estudo brasileiros são especializados em estudo por edital; os apps de massa organizam listas; as ferramentas internacionais de auto-agendamento são em inglês e em dólar. A combinação "vida inteira + integrações de trabalho + aprovação do replanejamento + reais" é a aposta de diferenciação, e precisa ser validada com usuários.

**[Interpretação]** MCP não deve ser vendido como exclusividade: Akiflow e Sunsama também oferecem MCP [R31, R42]. É um item do pacote para o público técnico.

### 1.3. Declaração de Posicionamento
> Para **desenvolvedores, profissionais de tecnologia e estudantes de TI no Brasil** que acumulam trabalho, estudos e projetos paralelos e se cansaram de listas de tarefas infinitas e atrasadas, o **Rotina** é um **assistente de planejamento automático baseado na sua capacidade real** que transforma prazos, prioridades, hábitos e compromissos do calendário em um plano executável que você revisa e aprova. Diferente de apps de checklist/hábitos (que só listam pendências), de planejadores focados só em estudo e de ferramentas estrangeiras de auto-agendamento (cobradas em dólar, estimadas entre ≈ R$ 56 e ≈ R$ 277/mês conforme o plano), o Rotina propõe **um plano unificado da rotina, em português, com preço em reais e integrado ao ecossistema técnico (Google Calendar, GitHub, Notion, Slack, iCal e MCP)**.

*Status:* posicionamento recomendado, pendente de formalização e aprovação na `#284`.

### 1.4. Pilares da Proposta de Valor
1. **O plano é o produto:** sair da lista para um dia realista com pouco esforço.
2. **Sugerir, nunca impor:** o sistema propõe e o usuário aprova; a explicação de cada bloco depende da `#231`.
3. **Honestidade sobre o tempo:** mostrar quando algo não cabe até o prazo.
4. **Preço justo e transparente em reais:** sem dark patterns, sem anúncios e sem cobrança surpresa.

### 1.5. ICP inicial (alinhado à `#284`)
- **[Recomendação / DEC-002]** Desenvolvedores, profissionais de tecnologia e estudantes de TI no Brasil que misturam trabalho, estudo e projetos.
- **[Hipótese]** Esse público já usa as integrações que o Rotina tem e tolera beta web + APK Android.
- **Expansão posterior [Hipótese]:** estudantes de alta carga e autônomos. Concurseiros não são o primeiro foco, pois já há planejadores especializados nesse nicho.
- **[Fato verificado]** O `PRODUCT.md` ainda descreve "uso pessoal, sem público externo previsto"; a `#284` trata dessa atualização.

---

## 2. Modelo de Negócio

- **Estrutura principal proposta:** Freemium + assinatura **Rotina Pro** mensal/anual em reais, com **Passe Fundador** limitado como instrumento de validação. Detalhes em `monetization-strategy.md`.
- **Preço:** as faixas R$ 19,90–24,90/mês, R$ 149–189/ano, plano estudante e Passe Fundador são **[Hipótese] sem validação**.
- **Economia unitária:** **[Interpretação]** O motor determinístico evita custo variável de LLM por plano gerado, o que tende a manter baixo o custo marginal por usuário. **Os custos reais de VPS, e-mail, gateway, lojas e impostos não foram levantados**; não há base hoje para afirmar margem bruta.
- **Sequência disciplinada:** provar ativação e retenção no beta fechado → validar disposição de pagamento → só então construir cobrança recorrente (`#271`).

---

## 3. Sequência de Execução Acordada com o PO

| Ordem | Etapa | Issues / referência | Objetivo |
|---|---|---|---|
| 1 | Consolidar a documentação estratégica | PR `#286` (`docs/product-strategy`) | Ter uma base única de mercado, monetização, negócio e decisões |
| 2 | Fechar ICP e posicionamento | `#284` | Critério para priorizar backlog e definir Grátis/Pro |
| 3 | Travas pré-beta | `#281` (links de Privacidade e Termos no cadastro/login), `#282` (backup criptografado), `#285` (métricas de ativação/retenção), `#234` (error boundary), `#274` (bug em hábitos que não são de tempo), `#231` (explicação dos blocos) | Beta fechado seguro, mensurável e confiável |
| 4 | Reduzir custo de troca | `#238` (importação CSV/Todoist) | Facilitar migração de quem já usa outras ferramentas |
| 5 | Testes de preço e cobrança | `#271`, conforme plano de validação em `monetization-strategy.md` | Medir disposição de pagamento antes de construir billing |
| 6 | Distribuição em lojas | Play Store; iOS depois (DEC-005, `#228` PWA como alternativa) | Só após retenção e sinais de receita |

**[Recomendação]** Não iniciar a etapa 5 antes de concluir as etapas 1–4, salvo decisão explícita do Arthur.

---

## 4. Estratégia de Aquisição dos Primeiros Usuários (0 → 300 usuários no Brasil)

*Sem verba de mídia paga inicialmente; foco em canais orgânicos próximos do ICP (tech/devs/estudantes de TI). A meta de 300 usuários é **[Hipótese]** de planejamento, sem base histórica.*

1. **Construção em público e lançamento técnico:**
   - Publicações no **TabNews** e **r/brdev** sobre o problema (listas de tarefas quando se concilia trabalho + estudos + projetos), o motor por capacidade e as integrações GitHub + Notion + MCP.
   - **LinkedIn** e **X/Twitter** com vídeo curto mostrando lista + capacidade + compromissos do Google Calendar → plano da semana aprovado.
2. **Conteúdo comparativo de busca (SEO):**
   - Páginas como "alternativa em português e em reais a Motion e Sunsama" e "como transformar tarefas do Todoist ou Notion em um plano diário". Evitar alegações não comprovadas, como "único" ou "sem concorrentes".
3. **Comunidades (expansão secundária):**
   - Discords/Telegrams de programação, faculdades de computação e, depois, comunidades de estudo.
4. **Indicação (após validação):**
   - Benefício para quem indica e para o indicado, somente quando houver plano pago definido.
5. **Descoberta mobile (etapa 6 da sequência):**
   - Play Store otimizada para buscas em português, depois da validação.

**[Interpretação]** CAC orgânico não é zero: exige tempo constante de conteúdo e comunidade. Não há dado próprio de conversão por canal.

---

## 5. Retenção — Risco #1 do Negócio

- **[Fato verificado — fontes secundárias]** Benchmark de retenção 2026 para produtividade: D1 52%, D7 32%, **D30 20%** [R24]. Churn médio estimado em apps de hábitos: **11,3% ao mês**, com "perda de motivação" (43%) e "alternativas gratuitas suficientes" (25%) como principais motivos de cancelamento [R25].
- **[Fato verificado]** O Rotina ainda não tem métricas de uso; a `#285` trata da instrumentação.
- **[Interpretação]** Sem retenção, aquisição e preço não sustentam o negócio. Por isso retenção é o risco #1, antes de monetização, Play Store ou iOS.

| Causa de abandono | Contra-medida concreta no Rotina | Métrica-alvo (Hipótese) |
|---|---|---|
| Não entendeu o valor no 1º acesso | Onboarding guiado até o **1º plano aprovado** + simplificação progressiva do menu; ajuda ao usuário (`#273`) | >= 50% dos cadastros aprovam o 1º plano no Dia 0 |
| Não confia no plano gerado | **Explicação por bloco (`#231`)** com prazo, prioridade e capacidade | >= 60% dos planos gerados são aprovados sem descarte |
| Esquece de abrir o app | **Resumo diário por e-mail (`#227`)** e/ou **PWA com lembretes (`#228`)** + Slack | D7 >= 25% e D30 >= 12% entre ativados, como piso; meta de referência D30 ~20% [R24] |
| Culpa ao atrasar | Replanejamento proposto, com aprovação, sem punição visual; XP discreto | >= 3 planos aprovados por semana por usuário retido |
| Custo de troca / dados presos em outra ferramenta | Importação do Notion (existente) e CSV/Todoist (`#238`) | % de novos usuários que importam tarefas |

---

## 6. Diferenciação Competitiva

1. **Produto:** motor determinístico por capacidade, prazos, prioridades, janelas e ocupação do Google Calendar, com propostas aprovadas pelo usuário. **[Interpretação]** Diferencial plausível, mas não exclusivo no mercado (Structured e planejadores de estudo também automatizam partes do planejamento).
2. **Ecossistema técnico:** GitHub + Notion + Slack + Google Calendar + iCal + MCP em um produto em português. **[Interpretação]** Combinação relevante para o ICP; MCP isoladamente não é exclusivo.
3. **Local:** português, fuso local, possibilidade de cobrança em reais (inclusive Pix). **[Fato verificado]** Páginas de Privacidade e Termos existem no código, mas os links no cadastro/login estão pendentes (`#281`); conformidade LGPD completa ainda depende de pendências abertas.

---

## 7. Riscos Principais

| # | Risco | Evidência | Mitigação |
|---|---|---|---|
| 1 | **Retenção baixa** | Benchmarks secundários [R24, R25]; sem métricas próprias | `#285`, onboarding, `#231`, lembretes |
| 2 | Substitutos gratuitos | Google Calendar + Tasks, Loop, planos gratuitos [R10, R12, R34] | Provar valor do plano automático no beta |
| 3 | Concorrentes acessíveis em reais com automação parcial | Structured, planejadores de estudo [R20–R23] | Foco no ICP técnico e na rotina unificada |
| 4 | Disposição de pagamento desconhecida | Nenhum pagamento externo | Plano de validação em `monetization-strategy.md` |
| 5 | Distribuição limitada | APK fora da Play Store; iOS não validado | Beta com público técnico; lojas depois |
| 6 | Pendências de confiança e LGPD | `#281`, `#282`, `#283`, `#236` | Concluir travas pré-beta |
