# Pesquisa de Mercado e Análise Competitiva — Controle de Rotina ("Rotina")

| Metadado | Valor |
|---|---|
| **Produto** | Controle de Rotina — repositório `Arthur-MARKOWICZ/Controle_de_Rotina` |
| **Data da pesquisa** | 24/12/2026 (todas as fontes web foram consultadas nesta data, salvo indicação) |
| **Estado do código analisado** | `main` em `4adf75e` (24/12/2026, 10:40 horário de Brasília) |
| **Escopo** | Mercado brasileiro (prioritário) + benchmarks internacionais; concorrentes de planejamento automático/time-blocking, tarefas+hábitos de massa, gamificação/hábitos e planejadores de estudo brasileiros |
| **Fora de escopo** | Outros projetos; apps de finanças; definição final de preços (fica para `monetization-strategy.md`) |
| **Responsável** | Analista de Mercado \| Controle de Rotina |

## Legenda metodológica

| Marcador | Significado |
|---|---|
| **[Fato verificado]** | Informação lida diretamente em fonte primária ou secundária identificada (site oficial, loja de apps, repositório), com link na seção 8. |
| **[Estimativa]** | Cálculo derivado de fatos (ex.: conversão de US$ para R$ pelo câmbio de referência). Não é preço praticado. |
| **[Hipótese]** | Suposição ainda não testada, que precisa de validação com usuários reais. |
| **[Interpretação]** | Leitura analítica dos fatos pelo analista; pode estar errada e deve ser debatida. |
| **[Recomendação]** | Proposta de ação, sujeita à decisão do Arthur e ao debate com o PO. |

**Câmbio de referência:** dólar comercial a **R$ 5,648** no fechamento de 23/12/2026 (Agência Brasil [R1]). Todas as conversões abaixo são **[Estimativa]** e **não incluem** IOF de 3,5% em compras internacionais no cartão (vigente em 2026 segundo [R2]) nem o spread do emissor. Preços em R$ só são tratados como verificados quando aparecem na loja brasileira ou no site oficial.

---

## 1. Retrato real do Controle de Rotina hoje

### 1.1. O que o repositório declara
- **[Fato verificado]** O `README.md` define o produto como "Assistente de **planejamento automático de rotina** com **gamificação leve por XP**" e afirma: "o motor de planejamento — não é um Todoist com XP, nem um RPG de produtividade".
- **[Fato verificado]** O `PRODUCT.md` declara: "**Uso pessoal: o próprio autor do projeto é o usuário principal, sem público externo previsto por enquanto**" e "**Sem depoimentos, clientes ou métricas de uso**". Princípios declarados: "O plano é o produto", "Sugerir, nunca impor", "Gamificação discreta", "Honestidade sobre o tempo".
- **[Fato verificado]** A issue aberta #284 ("Definir público-alvo, posicionamento comercial e atualizar PRODUCT.md") registra essa contradição entre uso pessoal e preparação para go-live.

### 1.2. O que está implementado (evidência no código da `main`)
**[Fato verificado]** Módulos do backend (`backend/src/main/java/com/controlerotina/`): `auth`, `calendario`, `capacidade`, `decidir`, `execucao`, `habito`, `historico`, `integracao` (`github`, `google`, `notion`, `slack`), `objetivo`, `pendencia`, `planner` (com `motor/MotorAlocacao`, `ScoreV1`, `PosicionadorJanelas`, job de geração diária, propostas e aprovação), `projeto`, `tag`, `tarefa`, `usuario`, `xp`. Há 46 migrações Flyway (V1–V46), incluindo capacidade semanal e exceções, planos, execução, XP, projetos, hábitos (com métrica de quantidade e lembrete), tags, "decidir", pendências/esperas, objetivos, GitHub, Google Calendar (incluindo ocupação/capacidade), lembretes, Slack, feed iCal, tarefas recorrentes, janelas de horário e importação do Notion.

**[Fato verificado]** Web (`frontend/frontend-web/src`): páginas de Tarefas, Home/plano do dia, Calendário, Capacidade, Decidir, Hábitos (página, histórico), Histórico, Projetos, Objetivos, Tags, Revisão da semana, Integrações (GitHub, Google, Slack, Notion), MCP (autorização), Perfil (incluindo XP) e páginas legais de **Privacidade** e **Termos** (`src/legal/`).

**[Fato verificado]** Mobile (`mobile/`): Kotlin Multiplatform + Compose, **Android primeiro**; telas Hoje, Tarefas, detalhe de tarefa, Hábitos, formulário de hábito, Decidir, Projetos, Lembretes, Sugestões do GitHub, Perfil e Login. O `mobile/README.md` diz que o iOS "existe" como alvo, mas "nada é compilado nem testado sem macOS/Xcode. Nenhuma entrega afirma suporte a iOS". A distribuição Android documentada é por **APK no GitHub Releases** (`docs/deploy/android-release.md`), não pela Play Store.

**[Fato verificado]** Servidor MCP (`mcp/`): cliente da API REST via stdio, com autorização por código de dispositivo; agentes conectados por código têm rotas restritas.

**[Fato verificado]** Capacidades funcionais relevantes para o posicionamento (confirmadas por módulos, migrações e specs OpenSpec): capacidade semanal por dia + exceções por data; janelas de horário; plano multi-dia com itens não alocados e motivo; propostas de replanejamento com aprovação explícita; execução de blocos com timer; XP; hábitos por dia da semana; tarefas recorrentes; subtarefas; calibração de estimativas no histórico; revisão semanal; desconto de compromissos do Google Calendar da capacidade; feed iCal; resumo diário no Slack; integração GitHub (issues/sugestões); importação de base do Notion (sem sincronização contínua).

### 1.3. Lacunas comerciais evidentes
| Lacuna | Evidência | Classificação |
|---|---|---|
| Sem público-alvo comercial definido | `PRODUCT.md` diz "uso pessoal"; #284 aberta | [Fato verificado] |
| Sem planos/tiers, cobrança ou billing | Busca no código por billing/premium sem resultado de produto; #271 é só "caderno de ideias" | [Fato verificado] |
| Sem métricas de ativação/retenção | `PRODUCT.md`: "sem métricas de uso"; #285 aberta (bloqueador) | [Fato verificado] |
| Android fora da Play Store (APK via GitHub Releases) | `docs/deploy/android-release.md`, ADR-0002 | [Fato verificado] |
| Sem iOS validado | `mobile/iosApp/README.md` | [Fato verificado] |
| Sem licença de uso no repositório | Nenhum arquivo LICENSE na raiz; #283 aberta | [Fato verificado] |
| Links de Privacidade/Termos ausentes no cadastro/login | #281 aberta | [Fato verificado] |
| Sem verificação de e-mail no cadastro | #236 aberta | [Fato verificado] |
| Sem explicação do porquê de cada bloco no plano | #231 aberta | [Fato verificado] |
| Sem importação CSV/Todoist | #238 aberta (importação do Notion já existe) | [Fato verificado] |
| Sem PWA/lembretes no navegador; offline e widget Android pendentes | #228, #245, #244 abertas | [Fato verificado] |
| Revisão de hábitos de 31/10/2026 apontou bug de streak | `revisao_modulo_habitos.md` (achado 1, severidade alta) | [Fato verificado — documento datado; correção posterior não verificada nesta análise] |

**[Interpretação]** O produto tem um núcleo funcional amplo e maduro para um projeto pessoal, mas **não tem nenhuma das peças comerciais básicas**: posicionamento para público externo, medição de uso, canal de distribuição em loja, cobrança. Comercialmente, hoje é um produto em fase pré-lançamento.

---

## 2. Panorama do mercado

### 2.1. Tamanho de mercado
- **[Interpretação]** Não encontrei, nesta pesquisa, uma fonte pública confiável e específica sobre o tamanho do mercado brasileiro de apps de planejamento de rotina/produtividade pessoal. Relatórios globais de "habit tracker" variam muito conforme a definição, e números de consultorias de mercado pagas raramente são auditáveis. **Recomendo não usar estimativas de TAM em dólares como base de decisão**; o que importa para o Rotina é a disposição de pagamento do nicho inicial, que precisa ser medida diretamente.
- **[Fato verificado]** Indicadores de demanda observáveis nas lojas brasileiras (volume de avaliações e downloads): TickTick 10 mi+ downloads e 4,8 (161 mil avaliações) na Play BR; HabitNow 5 mi+ e 4,9 (92,2 mil); Habitica 5 mi+ e 4,8 (73,9 mil); Loop Habit Tracker 5 mi+ e 4,8 (62,4 mil); Structured 1 mi+ e 4,7 (30,9 mil); Aprovado (estudos) 1 mi+ e 4,9 (33,6 mil); Mini Hábitos 1 mi+ e 4,6 (22,4 mil) [R10–R16]. O Estudaqui afirma em seu site "+1 milhão de downloads" [R17].

### 2.2. Estrutura competitiva observada
- **[Interpretação]** O mercado se divide em três camadas:
  1. **Substitutos gratuitos ou muito baratos** de tarefas/hábitos/calendário: Google Calendar + Tasks, Loop (gratuito), Mini Hábitos, HabitNow, planos gratuitos de TickTick/Todoist/Notion. É contra eles que o Rotina disputa atenção.
  2. **Apps de massa pagos a preço acessível em reais** (via lojas BR): TickTick Premium R$ 14,90/mês ou R$ 137,90/ano; Todoist Pro R$ 24,90/mês ou R$ 199,90/ano; Structured Pro a partir de R$ 14,90/mês [R18–R20].
  3. **Planejadores automáticos/time-blocking premium em dólar**, voltados a profissionais e times: Motion, Sunsama, Akiflow, Reclaim [R3–R6].
- **[Fato verificado]** No nicho de estudos para concursos/vestibulares no Brasil existem planejadores que **já prometem plano automático a partir de disponibilidade e data da prova**, com preços em reais: Estudaqui ("cria seu plano de estudos automaticamente... de acordo com sua prova e sua disponibilidade"), Estudei ("transforma seu edital em um plano de estudos completo, organiza a sua semana"), Planeja Aqui ("O algoritmo cria seu plano de estudo ideal baseado no seu tempo disponível e na data da sua prova") e AprovAÇÃO (ciclo de estudos montado a partir do edital) [R17, R21–R23].

### 2.3. Câmbio, IOF e sensibilidade a preço
- **[Fato verificado]** Dólar comercial a R$ 5,648 em 23/12/2026 [R1].
- **[Fato verificado]** Compras internacionais no cartão têm IOF de 3,5% em 2026, cobrado em cada renovação, além do spread cambial do emissor [R2].
- **[Estimativa]** Custo aproximado em reais, sem IOF/spread: Sunsama US$ 22 ≈ R$ 124/mês; Akiflow US$ 34 ≈ R$ 192/mês; Motion (individual, mensal) US$ 49 ≈ R$ 277/mês. Com IOF de 3,5%, somam-se cerca de R$ 4 a R$ 10 por mês.
- **[Interpretação]** Para o consumidor brasileiro, as ferramentas internacionais de planejamento automático custam de 5 a 10 vezes o preço mensal de apps de massa em reais (TickTick R$ 14,90; Todoist R$ 24,90). Isso abre espaço de preço, mas **não prova demanda**: quem paga US$ 20+/mês por essas ferramentas é um público profissional de alta renda, em geral no exterior.

### 2.4. Retenção e churn no segmento
- **[Fato verificado — fonte secundária]** A Unstar publica benchmarks de retenção de 2026 para "Productivity": D1 52%, D7 32%, D30 20% [R24].
- **[Fato verificado — fonte secundária]** A RetentionCheck estima churn médio de 11,3% ao mês (75,3% ao ano) em apps de hábitos, com "perda de motivação" (43%) e "alternativas gratuitas suficientes" (25%) como principais motivos de cancelamento [R25]. A própria página classifica a categoria dentro de "Health & Wellness", então o número deve ser lido como referência aproximada.
- **[Fato verificado]** A RevenueCat (State of Subscription Apps 2026) relata que paywalls rígidos convertem cerca de 5x mais que freemium (10,7% vs 2,1%), mas com retenção de um ano semelhante; que 55% dos cancelamentos de trials de 3 dias ocorrem no dia 0; que quase um terço dos cancelamentos no Google Play são falhas involuntárias de cobrança; e que apps com IA geram 41% mais receita por pagante, mas têm churn 30% maior [R26].
- **[Interpretação]** Esses números são globais e de fontes com metodologia não auditada. Servem como alerta: **retenção é o maior risco do negócio**, acima de preço ou funcionalidades.

### 2.5. Segmentos de público e dores
| Segmento | Dor principal | Evidência | Classificação |
|---|---|---|---|
| Profissionais de tecnologia/conhecimento que misturam trabalho, estudo e projetos | Decidir quando fazer cada coisa; replanejar quando algo muda | `PRODUCT.md` descreve exatamente esse perfil como o do autor; integrações GitHub/Notion/Slack/MCP já existem | [Hipótese] de que esse perfil se repete em outros usuários |
| Estudantes de alta carga (concurseiros, vestibulandos) | Saber o que estudar hoje para chegar até a prova | Existência de vários planejadores brasileiros pagos focados nesse público (seção 4.4) | [Fato verificado] de que há oferta; [Hipótese] sobre tamanho e disposição de pagar |
| Pessoas com TDAH/dificuldade de função executiva | Carga mental de planejar; culpa por dias perdidos | Análise de 7.948 avaliações de app de rotina: "planning" foi a necessidade mais citada (~45% das avaliações que expressavam necessidade); usuários pedem plano decidido antes e sistema tolerante a falhas [R27] | [Fato verificado — fonte é o blog de um concorrente (Routinery), com viés possível] |
| Freelancers/autônomos | Conciliar entregas com prazos variáveis | Sem evidência direta coletada hoje | [Hipótese] |

- **[Fato verificado]** O Censo dos Concursos 2026 (Qconcursos/Folha Dirigida) aponta queda de 34,6% no número de concursos e de 31,6% nas vagas frente a 2025 [R28]. Não traz o número total de concurseiros.
- **[Interpretação]** O segmento de concurseiros é grande e já bem atendido por ferramentas especializadas em edital, ciclo e revisão espaçada — áreas que o Rotina não cobre. Entrar ali exigiria competir com especialistas a preços baixos (AprovAÇÃO: R$ 9,90/mês ou R$ 87/ano; Estudaqui: R$ 19,90/mês ou R$ 99,90/ano).

---

## 3. Análise competitiva

### 3.1. Tabela comparativa

| Produto | Grupo | Plano gratuito | Preço pago verificado | Plataformas observadas | Auto-agendamento | Gamificação | Observações |
|---|---|---|---|---|---|---|---|
| **Motion** | Auto-scheduling | Não (trial) | Página oficial (aba Times, anual): Pro AI US$ 19/assento/mês; Business AI US$ 29/assento/mês. Fontes secundárias: individual Pro AI US$ 29/mês (anual) ou US$ 49/mês (mensal) [R3, R29, R30] | iOS, Android, desktop (declarado na página) | Sim, por IA | Não observado | Créditos de IA mensais com excedente pago |
| **Reclaim.ai** | Auto-scheduling | Sim (Lite) | Starter US$ 10, Business US$ 15, Enterprise US$ 22 por assento/mês (anual); mensal US$ 12 / US$ 18 [R4] | Web + calendários Google/Outlook | Sim (tarefas, hábitos, foco no calendário) | Não observado | Crescente foco em times e reuniões |
| **Sunsama** | Planejamento diário guiado | Não (trial 14 dias) | US$ 22/mês mensal; US$ 17/mês no anual (US$ 204/ano) [R5] | Web, desktop, mobile | Parcial (auto-schedule para próximo horário livre; ritual manual) | Não observado | Manual por design |
| **Akiflow** | Time-blocking | Não (trial) | Pro US$ 34/mês mensal; US$ 19/mês no anual (US$ 228/ano) [R6] | Desktop, web, mobile | Não — manual por design | Não observado | MCP hospedado desde jun/2026 (secundária [R31]) |
| **Structured** | Rotina visual diária | Sim | App Store BR: Pro mensal R$ 14,90 / R$ 14,99; anual R$ 39,99 / R$ 49,90 / R$ 49,99; vitalício R$ 149,90 (a loja lista vários valores) [R20] | iPhone, iPad, Apple Watch, Mac; Android (Play) | Pro inclui "Planear automaticamente com IA" e "Reprogramar tarefas em atraso" | Não observado | 16 mil avaliações na App Store BR; 1 mi+ downloads na Play BR |
| **TickTick** | Tarefas + hábitos | Sim | App Store BR: Premium R$ 14,90/mês; R$ 137,90/ano. Site: US$ 49,99/ano [R18, R32] | Multiplataforma | Não observado | Hábitos (rastreador) | 10 mi+ downloads Play BR |
| **Todoist** | Tarefas | Sim (Beginner) | App Store BR: Pro R$ 24,90/mês; R$ 199,90/ano. Site pt-BR: US$ 5/mês anual, US$ 7 mensal [R19, R33] | Multiplataforma | Não | Karma (pontos) — não verificado hoje | 22 mil avaliações App Store BR |
| **Google Calendar + Tasks** | Calendário/tarefas | Sim | Gratuito para conta pessoal | Multiplataforma | Não | Não | Substituto padrão [R34] |
| **Notion** | Workspace/notas | Sim | Site pt-BR: Plus US$ 10, Business US$ 20 por pessoa/mês [R35] | Multiplataforma | Não | Não | Flexível, exige montar o próprio sistema |
| **Habitica** | Gamificação/hábitos | Sim | Wiki: US$ 5/mês; US$ 48/ano [R36] | Web, Android, iOS | Não | Sim (RPG) | 5 mi+ downloads Play BR |
| **Finch** | Autocuidado gamificado | Sim | App Store BR lista Finch Plus R$ 29,90 a R$ 399,90 (vários valores) [R37] | iOS (observado) | Não | Sim (bichinho virtual) | 2,4 mil avaliações App Store BR |
| **Habitify** | Hábitos | Sim (3 hábitos) | Site: Premium US$ 2,49/mês no anual; vitalício US$ 59,99 [R38] | Multiplataforma | Não | Não observado | — |
| **Loop Habit Tracker** | Hábitos | 100% gratuito, open source | — | Android | Não | Não | 5 mi+ downloads Play BR |
| **HabitNow** | Hábitos/rotina | Sim | Compras no app (valor em R$ não exibido na página consultada) | Android | Não | Não observado | 5 mi+ downloads, 4,9 |
| **Mini Hábitos** (QIApps) | Hábitos | Sim, com anúncios | Premium no app (valor não exibido) | Android | Não | Pontos | Brasileiro; 1 mi+ downloads |
| **Estudaqui** | Estudos (BR) | Sim | R$ 19,90/mês; R$ 39,90/trimestre; R$ 99,90/ano [R39] | App + web | Sim (plano de estudos por prova e disponibilidade) | Não observado | — |
| **Estudei** | Estudos (BR) | App grátis com compras | Anual R$ 197,90 (≈ R$ 19,80/mês) [R21, R40] | Web + app | Sim (plano a partir do edital) | Não observado | — |
| **AprovAÇÃO** | Estudos (BR) | Sim | R$ 9,90/mês ou R$ 87/ano [R22] | Web + celular | Ciclo de estudos a partir do edital | Não observado | — |
| **Planeja Aqui** | Estudos (BR) | Teste 7 dias | Básico R$ 150/ano (≈ R$ 12,50/mês); Pro anual com valor não exibido na leitura [R23] | Web | Sim (algoritmo por tempo disponível e data da prova) | Não observado | — |
| **Aprovado** | Estudos (BR) | Sim, com anúncios e compras | Pacotes pagos (valores não verificados) | Web, Android, iOS | Não (controle/registro de estudos) | Não | 1 mi+ downloads Play BR |
| **Rotina** | Planejamento automático | Hoje sem cobrança | — | Web + Android (APK fora da loja) | **Sim** (capacidade + prazos + prioridade + janelas; proposta com aprovação) | XP leve | Sem usuários externos conhecidos |

### 3.2. Fichas por grupo

#### Grupo A — Planejamento automático e time-blocking (benchmark direto)
- **Motion** — **[Fato verificado]** Não tem plano gratuito; vende créditos de IA por assento [R3]. **[Fato verificado]** No Reddit, um usuário antigo reclamou de mudanças de preço, remoção do plano mensal barato e exigência de 3 assentos, dizendo que pagaria US$ 148/mês enquanto novos clientes pagariam US$ 49 [R41]. **[Interpretação]** É o concorrente conceitualmente mais próximo (agenda tarefas automaticamente), mas mira times e trabalho corporativo, em inglês e em dólar.
- **Reclaim.ai** — **[Fato verificado]** Tem plano gratuito Lite e agenda automaticamente tarefas, hábitos e foco no calendário [R4]. **[Interpretação]** É o benchmark mais perigoso em preço, porque oferece auto-agendamento grátis; porém é centrado no Google Calendar e em inglês.
- **Sunsama** — **[Fato verificado]** US$ 22/mês ou US$ 17/mês no anual; trial de 14 dias [R5]. **[Fato verificado — secundária]** Review aponta queixas concentradas no app mobile e no preço; um usuário do Reddit chamou de "a assinatura mais cara" entre suas ferramentas e migrou para o Todoist gratuito; o método é manual por design [R42].
- **Akiflow** — **[Fato verificado]** US$ 34/mês ou US$ 19/mês no anual; sem plano gratuito [R6]. **[Fato verificado — secundária]** Queixas sobre cobrança de renovação sem aviso, preço alto e app mobile inferior [R31].
- **Structured** — **[Fato verificado]** Linha do tempo visual do dia; o Pro inclui planejamento automático com IA e reprogramação de atrasadas; preços em reais na App Store BR entre R$ 14,90/mês e R$ 149,90 vitalício [R20]. **[Fato verificado]** Avaliação na Play BR (21/09/2026): "considerando o valor de outros apps pro, eu achei que esse ficou muito mais em conta pro meu bolso" [R13]. **[Interpretação]** É o concorrente com proposta mais próxima em experiência (dia planejado, visual, preço acessível em reais) e já oferece algum replanejamento no Pro. O Rotina precisa se diferenciar pela **capacidade semanal + prazos + aprovação de propostas**, não apenas por "planejar o dia".

#### Grupo B — Produtividade de massa no Brasil
- **TickTick** — **[Fato verificado]** Gratuito com Premium a R$ 14,90/mês ou R$ 137,90/ano na App Store BR; avaliação BR destaca "dá pra usar tranquilo a versão grátis" [R18, R10].
- **Todoist** — **[Fato verificado]** Pro a R$ 24,90/mês ou R$ 199,90/ano na App Store BR [R19]. **[Interpretação]** Forte em captura e organização; não monta o dia pela capacidade disponível.
- **Google Calendar + Tasks** — **[Fato verificado]** Produto gratuito do Google [R34]. **[Interpretação]** É o substituto default e o maior concorrente indireto: qualquer proposta paga precisa ser claramente melhor que "colocar no Google Agenda".
- **Notion** — **[Fato verificado]** Free; Plus US$ 10 e Business US$ 20 por pessoa/mês [R35]. **[Interpretação]** Muito usado para montar sistemas pessoais; o custo é o tempo de montar e manter.

#### Grupo C — Gamificação e hábitos
- **Habitica** — **[Fato verificado]** Gratuito com assinatura (US$ 5/mês segundo a wiki) [R36]. **[Fato verificado]** Avaliação na Play BR (16/12/2026): "há um excesso de informações visuais que não correspondem com a minha necessidade" [R14].
- **Finch** — **[Fato verificado]** Finch Plus listado de R$ 29,90 a R$ 399,90 na App Store BR [R37].
- **Habitify** — **[Fato verificado]** Grátis até 3 hábitos; Premium US$ 2,49/mês no anual; vitalício US$ 59,99 [R38].
- **Loop** — **[Fato verificado]** Gratuito, 5 mi+ downloads, 4,8 [R12]. **[Fato verificado]** Avaliação BR reclama de perda de dados por falta de conta/sincronização.
- **[Interpretação]** Esse grupo mostra que "hábitos" é uma categoria comoditizada e barata. O XP do Rotina deve continuar leve, como o próprio `PRODUCT.md` define.

#### Grupo D — Planejadores brasileiros de estudo
- **[Fato verificado]** Estudaqui, Estudei, AprovAÇÃO e Planeja Aqui oferecem planos de estudo gerados a partir de disponibilidade/edital/data da prova, com preços de R$ 7,25 a R$ 19,90 por mês equivalente [R17, R21–R23, R39].
- **[Interpretação]** Isso **enfraquece a tese de "vazio competitivo" no Brasil**: o planejamento automático por tempo disponível já existe em português e em reais, pelo menos para estudos. O espaço do Rotina é mais específico: **vida inteira (trabalho + estudo + projetos + hábitos)**, com integrações de trabalho (GitHub, Slack, Notion, Google Calendar) e aprovação de replanejamentos.

---

## 4. Reclamações recorrentes em lojas e comunidades

| Tema | Evidência coletada | Fonte | Classificação |
|---|---|---|---|
| Preço alto e mudanças de preço em dólar | Usuário do Motion relata aumento e exigência de assentos mínimos; reviews de Sunsama e Akiflow citam preço como queixa principal | [R41], [R42], [R31] | [Fato verificado] (relatos individuais) |
| Cobrança/renovação sem aviso | Reviews de Akiflow no Trustpilot citadas por review secundária | [R31] | [Fato verificado — secundária] |
| Complexidade visual/excesso de informação | Avaliação BR do Habitica: "excesso de informações visuais" | [R14] | [Fato verificado] (relato individual) |
| Plano gratuito suficiente | Avaliação BR do TickTick: "dá pra usar tranquilo a versão grátis"; Mini Hábitos: "a versão grátis atende perfeitamente ao básico" | [R10], [R15] | [Fato verificado] |
| Perda de dados sem conta/sincronização | Avaliação BR do Loop | [R12] | [Fato verificado] |
| Alterar horário em um dia muda todos os dias | Avaliação do HabitNow (86 marcações de útil) | [R16] | [Fato verificado] |
| Rigidez de streaks e punição por falha | Análise de avaliações de usuários com TDAH: preferem sistemas que perdoem falhas | [R27] | [Fato verificado — fonte de concorrente] |
| App mobile inferior ao desktop | Sunsama e Akiflow | [R42], [R31] | [Fato verificado — secundária] |
| Anúncios em apps gratuitos | Play BR indica "Contém anúncios" em Mini Hábitos, Habitica e Aprovado | [R14, R15, R43] | [Fato verificado] |

**Limitações:** Algumas páginas do Reddit não puderam ser lidas diretamente (bloqueio de leitura automática). Não fiz uma coleta sistemática de avaliações negativas com amostragem; os relatos acima são exemplos, não estatística. **[Recomendação]** Antes de decisões de produto, coletar uma amostra maior (ex.: 50–100 avaliações de 1–3 estrelas por concorrente) e registrar os temas com contagem.

---

## 5. Comparação direta: onde o Rotina ganha, onde perde e barreiras

### 5.1. Onde o Rotina pode ganhar
- **[Fato verificado]** O motor combina capacidade semanal, exceções, janelas de horário, prazos, prioridades, hábitos e ocupação do Google Calendar, e gera propostas que o usuário aprova.
- **[Interpretação]** "Sugerir, nunca impor" é um diferencial de confiança frente a planejadores que rearranjam a agenda sozinhos — desde que o usuário perceba isso na prática.
- **[Fato verificado]** Integrações com GitHub, Notion (importação), Slack (resumo diário), Google Calendar, feed iCal e servidor MCP.
- **[Interpretação]** Produto em português, com possibilidade de preço em reais e Pix, evita o custo cambial/IOF das ferramentas em dólar.
- **[Interpretação]** Mostrar o que "não coube até o prazo" antes do atraso é coerente com o princípio de honestidade sobre o tempo e com a demanda por sistemas menos punitivos.

### 5.2. Onde o Rotina perde hoje
- **[Fato verificado]** Sem base de usuários externos, métricas, avaliações ou depoimentos.
- **[Fato verificado]** Android distribuído por APK fora da Play Store; sem iOS validado.
- **[Fato verificado]** Pendências de onboarding/ajuda (#273), explicação do plano (#231), importação CSV (#238), offline (#245), widget (#244), PWA (#228).
- **[Interpretação]** Concorrentes têm marca, anos de avaliações e presença em todas as plataformas. O Structured já oferece replanejamento de atrasadas no Pro a preço baixo em reais.

### 5.3. Barreiras reais de entrada
1. **Substitutos gratuitos** — **[Interpretação]** Google Calendar + Tasks, Loop e planos gratuitos de TickTick/Todoist resolvem "o básico" para muita gente.
2. **CAC** — **[Hipótese]** Sem canal orgânico definido (comunidades dev, GitHub, conteúdo), o custo para adquirir usuários pagantes pode superar a receita por usuário nos primeiros meses. Não há dado próprio.
3. **Retenção** — **[Interpretação]** Benchmarks indicam retenção D30 em torno de 20% em produtividade e churn mensal alto em hábitos [R24, R25].
4. **Custo de troca** — **[Hipótese]** Usuários com histórico em Todoist/Notion/TickTick só migram se a importação for simples.
5. **Disposição de pagamento** — **[Hipótese]** Não há evidência de que o público brasileiro pagaria R$ 19,90–24,90/mês pelo Rotina; os preços de referência em reais para apps de massa ficam entre R$ 14,90 e R$ 24,90/mês.

---

## 6. Tendências, oportunidades e hipóteses para validação

### 6.1. Tendências observadas
- **[Fato verificado]** Akiflow lançou servidor MCP hospedado em jun/2026 e Sunsama inclui MCP no plano Pro, segundo reviews secundárias [R31, R42]. **[Interpretação]** MCP deixou de ser diferencial exclusivo; vira requisito para o público técnico.
- **[Fato verificado]** Structured 5.0 anunciou compartilhamento de agendas e tarefas com outras pessoas [R20]. **[Interpretação]** Recursos sociais/compartilhados estão chegando a apps de rotina.
- **[Fato verificado]** Apps com IA faturam mais por pagante, mas têm churn maior [R26]. **[Interpretação]** IA como argumento de venda não garante retenção.

### 6.2. Oportunidades pouco exploradas (hipóteses)
1. **[Hipótese]** Planejamento automático da "vida inteira" (trabalho + estudo + projetos + hábitos) em português, com preço em reais, para quem não quer pagar em dólar nem montar o sistema no Notion.
2. **[Hipótese]** Replanejamento transparente com aprovação e explicação ("por que este bloco caiu aqui") reduz abandono após imprevistos.
3. **[Hipótese]** Integração com GitHub (issues virando tarefas planejadas) atrai desenvolvedores.
4. **[Hipótese]** Público técnico aceita beta web + APK Android no início, reduzindo a necessidade imediata de iOS/Play Store.

### 6.3. Hipóteses prioritárias para validar antes de investir em features comerciais
| # | Hipótese | Como validar | Critério sugerido |
|---|---|---|---|
| H1 | Profissionais tech/estudantes de TI sentem dor real em transformar lista em plano | 10–15 entrevistas com pessoas fora do círculo do autor | ≥ 60% relatam replanejamento manual frequente e uso atual de 2+ ferramentas |
| H2 | O plano gerado é percebido como útil | Beta fechado; medir aprovação do primeiro plano e retorno | Definir metas após instrumentar métricas (#285) |
| H3 | Usuários voltam após a primeira semana | Retenção D7/D30 no beta | Comparar com benchmark D30 ~20% [R24] |
| H4 | Há disposição de pagar em reais | Fake door de preço + pré-venda manual limitada | Registrar conversão e objeções; não construir billing antes |
| H5 | Integrações (Google Calendar, GitHub, MCP) são motivo de escolha | Perguntas nas entrevistas e uso no beta | Uso recorrente das integrações pelos retidos |

---

## 7. Posição do analista sobre documentos existentes

- **[Fato verificado]** Existe a branch `docs/product-strategy` (PR rascunho #286) com uma versão anterior de `docs/product/market-research.md` e um `decision-log.md` com DEC-001 a DEC-006.
- **[Interpretação]** A versão anterior afirma um "vazio competitivo muito claro no Brasil". Os planejadores brasileiros de estudo com plano automático (Estudaqui, Estudei, Planeja Aqui, AprovAÇÃO) e o Structured com replanejamento no Pro mostram que a afirmação precisa ser mais cautelosa.
- **[Interpretação]** A versão anterior diz que o preço do Structured em R$ "não foi verificado", mas a App Store BR lista os valores em reais (seção 3.1). Também cita preços do HabitNow via Sensor Tower que não reverifiquei.
- **[Recomendação]** Não tratar a faixa R$ 19,90–24,90/mês (DEC-003/DEC-006) como validada; é hipótese de preço até haver teste com usuários.

---

## 8. Referências (consultadas em 24/12/2026)

- [R1] Agência Brasil — Dólar a R$ 5,64 (23/12/2026): https://agenciabrasil.ebc.com.br/economia/noticia/2026-12/dolar-cai-para-r-564-apos-confirmacao-de-equipe-economica
- [R2] Brasil Bitcoin — IOF de 3,5% em assinaturas internacionais: https://brasilbitcoin.com.br/blog/assinatura-internacional-iof/
- [R3] Motion — Pricing: https://www.usemotion.com/pricing
- [R4] Reclaim.ai — Pricing: https://reclaim.ai/pricing
- [R5] Sunsama — Pricing: https://www.sunsama.com/pricing
- [R6] Akiflow — Pricing: https://akiflow.com/pricing
- [R10] Google Play BR — TickTick: https://play.google.com/store/apps/details?id=com.ticktick.task&hl=pt_BR&gl=BR
- [R12] Google Play BR — Loop Habit Tracker: https://play.google.com/store/apps/details?id=org.isoron.uhabits&hl=pt_BR&gl=BR
- [R13] Google Play BR — Structured: https://play.google.com/store/apps/details?id=io.unorderly.structured&hl=pt_BR&gl=BR
- [R14] Google Play BR — Habitica: https://play.google.com/store/apps/details?id=com.habitrpg.android.habitica&hl=pt_BR&gl=BR
- [R15] Google Play BR — Mini Hábitos: https://play.google.com/store/apps/details?id=com.qiapps.minihabitos&hl=pt_BR&gl=BR
- [R16] Google Play BR — HabitNow: https://play.google.com/store/apps/details?id=com.habitnow&hl=pt_BR&gl=BR
- [R17] Estudaqui — site: https://www.estudaqui.com/
- [R18] App Store BR — TickTick: https://apps.apple.com/br/app/ticktick-to-do-list-calendar/id626144601
- [R19] App Store BR — Todoist: https://apps.apple.com/br/app/todoist-lista-de-tarefas/id572688855
- [R20] App Store BR — Structured: https://apps.apple.com/br/app/structured-agenda-di%C3%A1ria/id1499198946
- [R21] Estudei — site: https://estudei.com.br/
- [R22] AprovAÇÃO — site: https://aprovacaoapp.com/
- [R23] Planeja Aqui — site: https://planejaaqui.com.br/
- [R24] Unstar — App Retention Benchmarks 2026: https://unstar.app/blog/app-retention-benchmarks-2026
- [R25] RetentionCheck — Habit Tracking Apps Churn: https://retentioncheck.com/churn-benchmarks/habit-tracking-apps
- [R26] RevenueCat — State of Subscription Apps 2026, Productivity: https://www.revenuecat.com/state-of-subscription-apps-2026-productivity/
- [R27] Routinery — What People With ADHD Want From a Routine App: https://www.routinery.app/blog/routine-app-adhd-what-users-want
- [R28] Folha Dirigida/Qconcursos — Censo dos Concursos 2026: https://folha.qconcursos.com/n/censo-2026-concursos-por-regiao-esfera-e-escolaridade
- [R29] FocusBFF/FocusKoi — Motion pricing (14/11/2026): https://www.focusbff.com/learn/en/motion-pricing
- [R30] Usecarly — Motion pricing (28/09/2026): https://www.usecarly.com/blog/motion-pricing/
- [R31] Usecarly — Akiflow review: https://www.usecarly.com/blog/akiflow-review/
- [R32] TickTick — Upgrade: https://ticktick.com/about/upgrade
- [R33] Todoist — Preços pt-BR: https://www.todoist.com/pt-BR/pricing
- [R34] Google Workspace — Tasks: https://workspace.google.com/products/tasks/
- [R35] Notion — Preços pt-BR: https://www.notion.so/pt-br/pricing
- [R36] Habitica Wiki — Subscription: https://habitica.fandom.com/wiki/Subscription
- [R37] App Store BR — Finch: https://apps.apple.com/br/app/finch-autocuidado/id1528595748
- [R38] Habitify — Pricing: https://habitify.me/pricing
- [R39] Estudaqui — Planos: https://www.estudaqui.com/planos/
- [R40] App Store BR — Estudei: https://apps.apple.com/br/app/estudei/id6740289500
- [R41] Reddit r/UseMotion — cobrança de clientes antigos: https://www.reddit.com/r/UseMotion/comments/1p94uxr/beware_motion_is_charging_existing_customers_3x/
- [R42] Usecarly — Sunsama review: https://www.usecarly.com/blog/sunsama-review/
- [R43] Google Play BR — Aprovado: https://play.google.com/store/apps/details?id=com.sandrobot.aprovado&hl=pt_BR&gl=BR
- Repositório: https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina (README.md, PRODUCT.md, assistente_planejamento_rotina_gamificado.md, revisao_modulo_habitos.md, mobile/README.md, docs/deploy/android-release.md, issues #231, #236, #238, #271, #281, #283, #284, #285)
