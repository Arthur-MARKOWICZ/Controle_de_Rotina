# Estratégia de Monetização — Controle de Rotina

**Data:** 24 de dezembro de 2026 (revisão 2, mesmo dia)  
**Responsáveis:** Analista de Mercado + Product Owner (PO) | Controle de Rotina  
**Base de evidências:** `docs/product/market-research.md` (revisão de 24/12/2026; referências citadas como [R#])  
**Issues relacionadas:** `#271` (ideias de cobrança), `#284` (ICP e posicionamento), `#285` (métricas de ativação e retenção)

> **Premissa fundamental:** Hoje o Controle de Rotina não possui camada de cobrança, conceito de plano/tier no banco de dados nem base de usuários externos validada. **Não devemos implementar gateway de pagamento antes de validar retenção real e disposição de pagamento (WTP).**

> **Legenda:** **[Fato verificado]** · **[Estimativa]** · **[Hipótese]** · **[Interpretação]** · **[Recomendação]**.
>
> **Aviso sobre preços do Rotina:** todas as faixas de preço do Rotina neste documento (incluindo **R$ 19,90–24,90/mês**, **R$ 149–189/ano**, plano estudante e Passe Fundador) são **[Hipótese] sem validação**. Nenhum usuário externo pagou ou declarou disposição de pagar esses valores. Elas só podem virar preço após o plano da seção 3.

---

## 0. Benchmarks de preço consistentes com a pesquisa de mercado

**Câmbio de referência [Fato verificado]:** dólar comercial a **R$ 5,648** no fechamento de 23/12/2026 [R1]. IOF de **3,5%** em compras internacionais no cartão em 2026 [R2]. Conversões são **[Estimativa]** e não incluem spread do emissor.

### 0.1. Concorrentes com preço em reais verificado nas lojas/sites brasileiros
| Produto | Plano gratuito | Preço verificado em R$ | Fonte |
|---|---|---|---|
| Structured Pro | Sim | **R$ 14,90–14,99/mês**; **R$ 39,99–49,99/ano**; **R$ 149,90 vitalício** (a App Store BR lista vários valores) | [R20] |
| TickTick Premium | Sim | **R$ 14,90/mês**; R$ 137,90/ano (App Store BR) | [R18] |
| Todoist Pro | Sim (Beginner) | **R$ 24,90/mês**; R$ 199,90/ano (App Store BR) | [R19] |
| Estudaqui Premium | Sim | **R$ 19,90/mês**; R$ 39,90/trimestre; **R$ 99,90/ano** | [R39] |
| Estudei | App grátis com compras | **R$ 197,90/ano** (≈ R$ 19,80/mês) | [R21, R40] |
| AprovAÇÃO | Sim | **R$ 9,90/mês** ou **R$ 87/ano** | [R22] |
| Planeja Aqui | Teste 7 dias | Básico **R$ 150/ano** (≈ R$ 12,50/mês) | [R23] |
| Finch Plus | Sim | R$ 29,90 a R$ 399,90 (vários valores listados na App Store BR) | [R37] |
| Loop Habit Tracker | 100% gratuito | — | [R12] |

### 0.2. Concorrentes internacionais cobrados em dólar
| Produto | Plano gratuito | Preço em USD [Fato verificado] | Estimativa em R$ (× 5,648) | Estimativa em R$ com IOF 3,5% |
|---|---|---|---|---|
| Motion Pro AI | Não (trial) | Times: US$ 19/assento/mês (anual) [R3]; individual: US$ 29/mês (anual) ou US$ 49/mês (mensal), segundo fontes secundárias [R29, R30] | ≈ R$ 107 (times, anual) · ≈ R$ 164 (individual, anual) · ≈ R$ 277 (individual, mensal) | ≈ R$ 111 · ≈ R$ 170 · ≈ R$ 286 |
| Sunsama | Não (trial 14 dias) | US$ 22/mês; US$ 17/mês no anual [R5] | ≈ R$ 124 · ≈ R$ 96 | ≈ R$ 129 · ≈ R$ 99 |
| Akiflow Pro | Não (trial) | US$ 34/mês; US$ 19/mês no anual [R6] | ≈ R$ 192 · ≈ R$ 107 | ≈ R$ 199 · ≈ R$ 111 |
| Reclaim.ai | Sim (Lite) | Starter US$ 10, Business US$ 15, Enterprise US$ 22 por assento/mês (anual); mensal US$ 12 / US$ 18 [R4] | Starter ≈ R$ 56 (anual) / ≈ R$ 68 (mensal) | ≈ R$ 58 / ≈ R$ 70 |
| Notion | Sim | Plus US$ 10, Business US$ 20 por pessoa/mês [R35] | ≈ R$ 56 · ≈ R$ 113 | ≈ R$ 58 · ≈ R$ 117 |
| Habitify Premium | Sim (3 hábitos) | US$ 2,49/mês no anual; vitalício US$ 59,99 [R38] | ≈ R$ 14 · ≈ R$ 339 | ≈ R$ 15 · ≈ R$ 351 |

**[Interpretação]** O intervalo de referência para o consumidor brasileiro é amplo:
- **Piso:** apps de hábitos gratuitos ou muito baratos e substitutos como Google Calendar + Tasks.
- **Faixa intermediária em reais:** R$ 9,90 a R$ 24,90/mês (planejadores de estudo brasileiros, TickTick, Todoist, Structured).
- **Teto:** ferramentas internacionais de planejamento automático, de ≈ R$ 56 a ≈ R$ 277/mês.

Uma hipótese de R$ 19,90–24,90/mês para o Rotina fica **no topo da faixa intermediária em reais**, perto do Todoist Pro (R$ 24,90/mês) e acima do TickTick (R$ 14,90/mês) e do Structured mensal (R$ 14,90–14,99). No anual, a hipótese de R$ 149–189 fica acima do TickTick (R$ 137,90), do Estudaqui (R$ 99,90) e do Structured (R$ 39,99–49,99), e abaixo do Todoist (R$ 199,90) e do Estudei (R$ 197,90). **Isso não prova que o preço será aceito**; apenas delimita a comparação.

---

## 1. Análise dos Modelos de Monetização

Para cada modelo: funcionamento, público pagante, valor adicional, recursos monetizáveis, faixa de preço em R$ (**[Hipótese]**), comparação competitiva, custos, prós/contras, complexidade e escalabilidade.

### Modelo 1 — Freemium + Assinatura Individual (Mensal e Anual) — **RECOMENDADO COMO MODELO PRINCIPAL, APÓS VALIDAÇÃO**

**Fronteira Free vs. Pro — Opção B aprovada na `#284` (alinhada a `PRODUCT.md`).** Preços e conversão desta fronteira são **[Hipótese]**, sujeitos aos gates de validação da seção 3 antes de implementar `#271`.

| Recurso | Free | Pro (hipótese) |
|---|---|---|
| Núcleo de planejamento utilizável (tarefas, capacidade, gerar/aprovar plano, execução, XP, hábitos) | Sim | Sim |
| 1 calendário Google somente-leitura | Sim (para não derrubar a ativação no Dia 0) | Sim |
| Sincronização completa de calendários | Não | Sim |
| GitHub, Notion, Slack | Não | Sim |
| MCP de escrita | Não | Sim |
| Preço e conversão | — | **[Hipótese]**; validar antes de `#271` |

1. **Funcionamento no produto:** Plano **Free** com núcleo de planejamento utilizável + **1 calendário Google somente-leitura** (Opção B, para não derrubar a ativação no Dia 0). Plano **Rotina Pro** (**[Hipótese]**) com sincronização completa de calendários + demais integrações técnicas avançadas (GitHub, Notion, Slack e MCP de escrita). O trial Pro de 14 dias da DEC-003 permanece só no histórico; o desenho vigente é a Opção B.
2. **Público pagante (hipotético):** ICP inicial da `#284`: desenvolvedores, profissionais de tecnologia e estudantes de TI no Brasil que misturam trabalho, estudo e projetos. Expansão posterior para estudantes de alta carga e autônomos. **[Hipótese]** sobre disposição de pagar.
3. **Valor adicional entregue:** Menos trabalho manual de replanejamento e de sincronização (Google Calendar, GitHub, Notion, Slack), planejamento de longo prazo com reservas de projeto e janelas, histórico/relatórios mais longos.
4. **Recursos monetizáveis candidatos (Pro), conectados à `#271`:**
   - Integrações contínuas no Pro (**[Hipótese]**): sincronização completa de calendários, GitHub, Notion, Slack e MCP de escrita. No Free, o compromisso aprovado é 1 calendário Google somente-leitura. A importação do Notion hoje é pontual, sem sincronização contínua **[Fato verificado no repositório]**; "importação contínua" seria recurso futuro.
   - **MCP com ferramentas de escrita/planejamento** — ideia registrada na `#271` (Free: consulta limitada; Pro: escrita e planejamento). **Não vender o MCP como diferencial exclusivo:** Akiflow (MCP hospedado desde jun/2026) e Sunsama (MCP incluído no Pro) também oferecem MCP, segundo reviews secundárias [R31, R42] **[Fato verificado — secundária]**. O MCP pode ser item do pacote Pro, mas não o argumento central de venda.
   - Histórico completo de execução/XP e relatórios avançados.
   - Múltiplos projetos ativos com reserva de capacidade, modelos de tarefas (`#240`) e ações em lote (`#239`).
   - **Regra técnica da `#271`:** restrições de tier aplicadas no backend, cobrindo também os logins alternativos do MCP (`login` / `auth-login --senha`).
   - **[Recomendação]** Só colocar atrás do paywall integrações que os usuários do beta realmente usem de forma recorrente (ver seção 3).
5. **Faixa de preço em reais — [Hipótese sem validação]:**
   - **Mensal:** R$ 19,90 a R$ 24,90/mês
   - **Anual:** R$ 149,00 a R$ 189,00/ano (equivalente a ~R$ 12,40–15,75/mês; desconto de ~37–38% sobre 12 mensalidades)
   - **Estudante (com comprovação simples):** 40–50% de desconto (~R$ 9,90/mês ou R$ 89/ano)
   - Também testar **R$ 14,90/mês** como ponto alternativo, por ser o preço mensal verificado de TickTick e Structured.
6. **Comparação competitiva:**
   - **[Estimativa]** Bem abaixo de Motion individual (≈ R$ 164–277/mês), Sunsama (≈ R$ 96–124/mês) e Akiflow (≈ R$ 107–192/mês); próximo ou acima do Reclaim Starter (≈ R$ 56–68/mês), que tem plano gratuito.
   - **[Fato verificado]** Na faixa em reais: TickTick R$ 14,90/mês, Todoist R$ 24,90/mês, Structured R$ 14,90–14,99/mês, Estudaqui R$ 19,90/mês.
   - **[Interpretação]** O Rotina não pode justificar preço apenas por "ser mais barato que Motion"; precisa mostrar valor superior aos apps em reais que o público já usa, inclusive os gratuitos.
7. **Custos:**
   - **Canal web (Pix/cartão via gateway brasileiro):** taxas de gateway e Pix. Os percentuais citados na versão anterior (~3,5% a 5% + taxa fixa) **não foram verificados nesta revisão**; consultar as tabelas oficiais de Stripe, Mercado Pago ou Asaas antes de decidir.
   - **Canal lojas (Google Play / App Store):** comissão da loja sobre assinaturas. Percentuais e programas para pequenos desenvolvedores **não foram verificados nesta revisão**. Além disso, a RevenueCat relata que quase um terço dos cancelamentos no Google Play são falhas involuntárias de cobrança [R26] **[Fato verificado — fonte secundária]**.
   - Infraestrutura: VPS + PostgreSQL atuais; custo real não levantado nesta revisão. Motor determinístico, sem custo variável de LLM por plano gerado **[Fato verificado no desenho do produto; custo em reais não medido]**.
   - E-mail transacional (Resend), emissão fiscal e contabilidade.
   - **[Recomendação]** Montar uma planilha de custos reais (VPS, domínio, e-mail, gateway, impostos) antes de fixar preço; hoje não há base para afirmar margem.
8. **Prós e contras:**
   - *Prós:* Receita recorrente previsível; plano grátis como porta de entrada sem cartão; alinha receita ao valor contínuo das integrações.
   - *Contras:* Depende de retenção (risco #1); plano grátis generoso pode reduzir conversão; plano grátis restritivo pode reduzir recomendação. **[Fato verificado — secundária]** A RevenueCat relata conversão maior em paywalls rígidos que em freemium (10,7% vs 2,1%), com retenção de um ano semelhante [R26]. **[Interpretação]** Isso não justifica paywall rígido no Rotina, porque o produto ainda precisa provar ativação; mas indica que o desenho do plano grátis deve ser testado, não assumido.
9. **Complexidade de implementação:** **Média** (campo de plano/tier em `Usuario`, webhooks do gateway, autorização por tier no backend conforme `#271`, tela de assinatura e cancelamento self-service).
10. **Escalabilidade:** **[Estimativa ilustrativa, não previsão]** 500 pagantes a ~R$ 15/mês equivalem a ~R$ 7.500/mês. Esse número só faz sentido depois de medir conversão e retenção reais.

**Canal de cobrança — [Recomendação]:** começar pela **web (Pix/cartão)**, coerente com a distribuição atual (web + APK Android fora da Play Store). Avaliar cobrança pelas lojas só quando houver publicação nelas, comparando comissão e experiência de pagamento.

---

### Modelo 2 — Passe Fundador / Compra Única Limitada — **RECOMENDADO COMO INSTRUMENTO DE VALIDAÇÃO, NÃO COMO RECEITA PRINCIPAL**
1. **Funcionamento:** Oferta limitada de acesso por 2 anos de Pro (ou vitalício apenas para recursos sem custo variável de terceiros), paga uma vez via Pix/cartão, conforme DEC-004 (limite de 30–100 contas).
2. **Público pagante:** Primeiros usuários engajados do beta, **fora do círculo pessoal do autor**.
3. **Valor adicional:** Acesso antecipado ao pacote Pro + canal direto com o criador + preço travado pelo período definido.
4. **Recursos:** Pacote Pro inicial (integrações contínuas + MCP de escrita + histórico).
5. **Faixa de preço — [Hipótese sem validação]:** R$ 199 a R$ 299 (pagamento único).
6. **Comparação:** **[Fato verificado]** Structured vitalício a R$ 149,90 na App Store BR [R20]; Habitify vitalício US$ 59,99 (≈ R$ 339) [R38]. **[Interpretação]** A referência do Structured enfraquece a comparação da versão anterior, que usava "US$ 99,99 ≈ R$ 550+". Um Passe Fundador de R$ 199–299 precisa justificar valor acima do vitalício do Structured.
7. **Custos:** Baixo custo variável; risco de passivo de suporte de longo prazo (argumento do PO na DEC-004). Pré-venda manual exige processo claro de entrega, recibo e reembolso (direito de arrependimento de 7 dias do CDC).
8. **Prós e contras:** *Prós:* mede pagamento real sem construir billing recorrente; gera caixa inicial. *Contras:* não gera recorrência; atrai quem já é fã; amostra pequena pode superestimar demanda.
9. **Complexidade:** **Baixa** (link de pagamento + marcação manual de conta fundadora).
10. **Escalabilidade:** **Baixa.** Serve para validar e financiar o início.

---

### Modelo 3 — Add-ons / Integrações Pagas Avulsas (ex.: apenas MCP ou Pack Dev)
1. **Funcionamento:** Cobrar separadamente por integrações (ex.: pacote GitHub + MCP).
2. **Público pagante:** Devs que usam agentes de IA e GitHub.
3. **Valor adicional:** Pagar só pelo que usa.
4. **Recursos:** MCP de escrita, GitHub sync, Notion, Slack.
5. **Faixa de preço — [Hipótese]:** R$ 7,90–12,90/mês por módulo.
6. **Comparação:** Pouco usual em produtividade pessoal; concorrentes agrupam em um plano pago.
7. **Custos:** Mesmo custo de gateway, com tíquete menor.
8. **Prós e contras:** *Contra forte:* aumenta complexidade de código, UX e preço para receita menor por usuário. MCP avulso ainda compete com MCP incluído em outros produtos [R31, R42].
9. **Complexidade:** **Média-Alta.**
10. **Escalabilidade:** **Baixa.** **[Recomendação]** Não fragmentar; manter no Pro.

---

### Modelo 4 — Planos Familiares ou Compartilhados
**Disponibilidade:** contas compartilhadas/equipes ficam **atualmente indisponíveis, mantidas como opção futura**. O lançamento inicial é focado em **B2C individual**.
1. **Funcionamento:** 2 a 5 contas com preço conjunto, ou compartilhamento de rotinas.
2. **Público pagante:** Casais, famílias, duplas de estudo ou pequenos grupos.
3. **Valor adicional:** Visibilidade conjunta.
4. **Recursos:** Espaços compartilhados e tarefas atribuíveis — **inexistentes hoje no código** **[Fato verificado]**.
5. **Faixa de preço — [Hipótese]:** R$ 34,90–49,90/mês (até 4 pessoas).
6. **Comparação:** **[Fato verificado]** O Structured 5.0 anunciou compartilhamento de agendas e tarefas com outras pessoas [R20]. **[Interpretação]** Compartilhamento deixa de ser incomum; não é diferencial garantido.
7. **Custos:** Desenvolvimento de compartilhamento/permissões, suporte.
8. **Prós e contras:** Pode aumentar retenção por compromisso social, mas exige reestruturar um domínio hoje individual, sem demanda comprovada.
9. **Complexidade:** **Alta.**
10. **Escalabilidade:** **Baixa no curto prazo.** Só reconsiderar se usuários pedirem.

---

### Modelo 5 — B2B / Times
**Disponibilidade:** o modelo B2B fica **atualmente indisponível, mantido como opção futura**. O lançamento inicial é focado em **B2C individual**.
1. **Funcionamento:** Licenças por assento para pequenas equipes ou empresas de tecnologia.
2. **Público pagante:** Pequenas equipes de TI, agências, squads.
3. **Valor adicional:** Gestão de licenças; eventualmente visão de equipe.
4. **Recursos:** O produto hoje é individual **[Fato verificado]**; recursos de equipe não existem.
5. **Faixa de preço — [Hipótese]:** próxima ao Pro individual por assento; sem base para definir.
6. **Comparação:** **[Fato verificado]** Motion, Reclaim e Notion cobram por assento e miram times [R3, R4, R35]. **[Interpretação]** B2B colocaria o Rotina contra produtos maduros de equipe.
7. **Custos:** Vendas, contrato, nota fiscal, suporte, administração de contas.
8. **Prós e contras:** Receita maior por contrato, mas ciclo de venda lento e produto ainda sem validação individual.
9. **Complexidade:** **Alta.**
10. **Escalabilidade:** **Incerta.** **[Recomendação]** Atualmente indisponível; mantido como opção futura, fora do lançamento inicial B2C individual, até haver retenção e receita B2C.

---

### Modelo 6 — Parcerias (educacionais, criadores, comunidades)
1. **Funcionamento:** Cupons ou códigos de ativação para turmas, mentorias, escolas de programação e criadores de conteúdo, com comissão ou desconto.
2. **Público pagante:** Alunos e seguidores trazidos pelo parceiro.
3. **Valor adicional:** Acesso com condição especial; para o parceiro, benefício para a audiência.
4. **Recursos:** Cupons/códigos; modelos de tarefas (`#240`) como material de parceria.
5. **Faixa — [Hipótese]:** desconto de estudante ou comissão a negociar; valores da versão anterior (R$ 8–15/aluno/mês; comissão de 20–30%) não têm evidência.
6. **Comparação:** **[Fato verificado]** Akiflow e Reclaim oferecem desconto para estudantes [R6, R4].
7. **Custos:** Tempo comercial, controle de cupons, repasse de comissão.
8. **Prós e contras:** Pode reduzir CAC; depende de produto já retentivo e de parceiros confiáveis.
9. **Complexidade:** **Média.**
10. **Escalabilidade:** **Média**, depois da validação B2C.

---

## 2. Visão Crítica do PO: Impacto na UX e Divergência com o Analista de Mercado

> **Conflito explícito registrado entre Analista de Mercado e PO (DEC-003):**
>
> - **Posição do Analista de Mercado:** Sugeriu colocar a integração com **Google Calendar (desconto de compromissos)** atrás do paywall Pro desde o dia 1, por ser o recurso de maior valor percebido e maior potencial de conversão.
> - **Posição do PO:** Discordou de bloquear 100% o Google Calendar no plano gratuito. Argumentou que o Google Calendar é o que faz o motor de planejamento parecer útil para quem já tem reuniões/aulas; bloquear totalmente impede o usuário de sentir o valor antes de pagar.
> - **Decisão conjunta original (DEC-003, histórico):** Oferecer **trial Pro completo de 14 dias sem cartão de crédito** no cadastro para o usuário experimentar o desconto de compromissos, manter o **loop central 100% gratuito** e cobrar no **Pro** pela **sincronização contínua de Google Calendar + GitHub + Slack + MCP de escrita**.
> - **Desenho aprovado na `#284` (Opção B):** **Free** com núcleo de planejamento utilizável + **1 calendário Google somente-leitura** (para não derrubar a ativação no Dia 0); **Pro (hipótese)** com sincronização completa de calendários + GitHub, Notion, Slack e MCP de escrita. Preços e conversão são **[Hipótese]**, sujeitos aos gates de validação antes de implementar `#271` (ver `decision-log.md`, REV-002).

**Regras inegociáveis de UX para monetização (PO):**
1. **Nunca bloquear o loop central** (criar tarefas, definir capacidade, gerar/aprovar plano e executar com timer).
2. **Nunca usar anúncios:** destrói a proposta de foco e calma do produto.
3. **Sem dark patterns:** cancelamento simples, preço transparente em reais, respeito explícito ao direito de arrependimento de 7 dias (CDC).
4. **Regra técnica da `#271`:** toda restrição de plano (incluindo MCP) deve ser aplicada **no backend**, removendo ou sujeitando ao mesmo tier os fluxos alternativos de login (`login` / `auth-login --senha`).

---

## 3. Plano de Validação de Disposição de Pagamento (obrigatório antes da `#271`)

**Pré-condições [Recomendação, alinhada à sequência com o PO]:**
- PR `#286` consolidado; `#284` fechada (ICP e posicionamento).
- Travas pré-beta resolvidas: `#281` (links de Privacidade e Termos no cadastro/login), `#282` (backup criptografado), `#285` (métricas de ativação e retenção), `#234` (error boundary), `#274` (bug de hábitos que não são de tempo), `#231` (explicação dos blocos).
- `#238` (importação CSV/Todoist) entregue, para reduzir custo de troca.
- Só então executar os testes abaixo. Play Store e iOS ficam para depois (DEC-005).

### 3.1. Etapas

| Etapa | O que fazer | Amostra / público | O que medir |
|---|---|---|---|
| V1 — Entrevistas | Roteiro sobre rotina atual, ferramentas usadas, replanejamento manual e reação a faixas de preço (R$ 14,90 / R$ 19,90 / R$ 24,90) com perguntas Van Westendorp | **10–15 pessoas fora do círculo do autor**, do ICP da `#284` | Dores relatadas; ferramentas pagas atuais e quanto pagam; faixa aceitável |
| V2 — Beta fechado | Uso real por pelo menos 30 dias, com métricas da `#285` (cadastro, 1º plano aprovado, D1/D7/D30) | Convidados do ICP, idealmente vindos de V1 | Ativação, retenção D7/D30, uso recorrente de integrações |
| V3 — Fake door ético | Tela "Plano Pro" com preço em R$ e botão de interesse que leva a formulário curto; informar depois que o plano ainda não está disponível | Usuários ativos do beta (D7+) | Taxa de clique e de envio do formulário; recurso mais desejado |
| V4 — Pré-venda manual | Passe Fundador limitado (DEC-004) via link de pagamento/Pix, com termos claros e reembolso | Usuários do beta e público do ICP fora do círculo pessoal | Número de compras reais; objeções de quem não comprou |

### 3.2. Critérios objetivos de decisão (go/no-go) — **[Recomendação; limiares são hipóteses a aprovar com o PO e o Arthur]**

| Critério | Go | Ajustar e repetir | No-go / repensar |
|---|---|---|---|
| Retenção D30 dos ativados no beta | ≥ 20% (referência: benchmark de produtividade D30 ~20% [R24], fonte secundária) | 12% a 19% | < 12% |
| Entrevistas (V1) | ≥ 60% relatam replanejamento manual frequente **e** ≥ 30% já pagam por alguma ferramenta de organização | Um dos dois atendido | Nenhum atendido |
| Fake door (V3) | ≥ 8% dos ativos D7+ clicam e deixam contato | 4% a 7% | < 4% |
| Pré-venda (V4) | ≥ 10 compras de pessoas fora do círculo pessoal | 5 a 9 compras | < 5 compras |

**Regras de decisão:**
- **Go para `#271`:** retenção em "Go" **e** pelo menos um sinal de pagamento (fake door ou pré-venda) em "Go".
- **Ajustar:** qualquer critério em "Ajustar" sem nenhum "No-go" → revisar proposta de valor, limites Grátis/Pro ou preço e repetir o teste.
- **No-go:** retenção em "No-go" → **não** construir cobrança; voltar ao produto e à retenção.
- Amostras pequenas geram incerteza alta. Registrar números absolutos, não só percentuais.

### 3.3. Experimentos complementares (mantidos da versão anterior)
1. **Van Westendorp com usuários ativos:** só perguntar preço a quem já gerou e aprovou pelo menos 3 planos.
2. **Análise de uso das integrações no beta:** medir quais integrações (Google Calendar, GitHub, Notion, Slack, MCP) os usuários conectam e mantêm por 14 dias. Só monetizar o que gera uso recorrente.
