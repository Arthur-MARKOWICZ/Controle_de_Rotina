# Análise de Produto — Controle de Rotina ("Rotina")

**Data da auditoria:** 24 de dezembro de 2026  
**Repositório auditado:** `Arthur-MARKOWICZ/Controle_de_Rotina` (branch padrão: `main`, último commit verificado: `4adf75e` em 24/12/2026)  
**Responsáveis:** Product Owner (PO) | Controle de Rotina, com revisão do Analista de Mercado

---

## 1. Resumo Executivo e Estado Real do Projeto

O **Controle de Rotina** ("Rotina") é um produto tecnicamente maduro para um projeto individual, mas **comercialmente ainda em estágio pré-produto (uso pessoal exclusivo)**. Conforme registrado no próprio `PRODUCT.md`, o autor é hoje o único usuário previsto, sem clientes externos, sem métricas de uso em produção e sem depoimentos.

Ao contrário da maioria dos projetos pessoais que ficam apenas no protótipo, a inspeção direta do código-fonte revela um sistema completo, bem arquitetado e altamente testado:
- **Backend:** Java 25, Spring Boot 4, Spring Security (JWT HS256 + refresh token em cookie HttpOnly com rotação e limpeza agendada), JPA/Hibernate, PostgreSQL 16, **46 migrações Flyway**, **27 controllers REST**, contrato **OpenAPI 3.1** (`contract/openapi.json`) validado por teste de integração (`ContratoOpenApiIT`), Actuator + Prometheus, Spotless, SpotBugs e JaCoCo.
- **Frontend Web:** React 19, TypeScript 6, Vite 8, React Router 7, code-splitting por rota, tipos gerados a partir do OpenAPI, temas claro/escuro com meta WCAG AA e **27 páginas/telas**.
- **Mobile:** Kotlin Multiplatform + Compose Multiplatform (`mobile/`), focado em **Android primeiro** (iOS apenas estruturado, **não validado**), com cliente REST direto, refresh token cifrado via Android Keystore e Sentry para relatórios de falha.
- **Servidor MCP:** Pacote `mcp/` em TypeScript (stdio), cliente da API REST, permitindo que agentes de IA interajam com tarefas/planos com autorização por código de dispositivo (`origem=MCP`) e restrição de rotas no backend (`ROTAS_AGENTE`).
- **Testes automatizados (contagem real de arquivos no repositório):** 234 arquivos de teste no backend, 242 no frontend web, 70 no mobile, 15 no MCP e 2 specs Playwright E2E (`e2e/tests/fluxo.spec.ts` e `proxy.spec.ts`). *(Nota: a execução prática desses testes não foi rodada neste ambiente; a cobertura efetiva e o tempo real em CI são classificados como **Não verificados** em execução local, embora o CI esteja configurado em `.github/workflows/deploy.yml` e `mobile.yml`.)*

---

## 2. Inventário Real de Funcionalidades

### 2.1. Implementado no código
*Nota crítica do PO: existir no código não equivale a estar validado com usuários reais.*

| Domínio | O que existe de fato no repositório | Observações críticas |
|---|---|---|
| **Autenticação e Conta** | Cadastro, login ("lembrar de mim"), JWT + refresh token rotativo, recuperação de senha por e-mail via Resend (fallback em log no dev), rate limit por IP (`AuthRateLimitFilter`), LGPD (exportação e exclusão de conta em `PerfilDadosPage.tsx`). | **Sem verificação de e-mail no cadastro** (issue aberta `#236`) e **sem gestão de sessões ativas** (`#237`). |
| **Tarefas** | CRUD completo, criação rápida só com título, duração em minutos, prazo opcional, atraso automático, prioridade, subtarefas/descrição, tags, **tarefas recorrentes** (diárias, semanais, mensais — `V44`). | Faltam ações em lote (`#239`), modelos com subtarefas (`#240`) e importação CSV/Todoist (`#238`). |
| **Motor de Planejamento (Core)** | Geração automática multi-dia cruzando capacidade semanal (`V4`), exceções por data (`V5`), janelas de horário no dia (`V45`), prazos e prioridades; detecção de conflito ("não coube até o prazo"), propostas de replanejamento, revisão e aprovação explícita (`PlanoController`, `PlannerGeracaoService`). | Falta explicar de forma transparente ao usuário **por que cada bloco caiu naquele dia** (`#231`), algo essencial para gerar confiança no algoritmo. |
| **Execução e Gamificação (XP)** | Execução de blocos com timer (`ExecucaoController`), histórico de execução (`HistoricoController`), cálculo de XP por tempo efetivo/bloco concluído, níveis e página de histórico de XP (`PerfilXpPage`). | Falta modo foco dedicado (`#230`) e modo Pomodoro (`#241`). |
| **Hábitos** | Hábitos leves por dia da semana, página de edição/panorama (`HabitoPaginaPage`) e histórico/calendário (`HabitosHistoricoPage`). | **Bug funcional aberto (`#274`):** na web, hábitos que não são baseados em tempo não oferecem ação de "começar"/executar adequadamente. |
| **Projetos, Objetivos e Decidir** | Gestão de projetos com reserva de capacidade (`ReservaProjetoController`), objetivos com detalhe (`ObjetivosPage`), tela `DecidirPage` para triagem/priorização, calendário (`CalendarioPage`) e feed iCal somente leitura (`V42`). | Alta densidade de módulos para um usuário novo; risco de sobrecarga cognitiva no primeiro acesso. |
| **Integrações** | **Google Calendar** (espelhamento de prazos + desconto automático de compromissos ocupados na capacidade diária — `V43`), **GitHub App** (vínculo com issues, webhooks, sync automática e crédito de tempo ao fechar issue), **Slack** (resumo diário às 07:00 BRT), **Notion** (importação de base como tarefas — `V46`) e **MCP** (agentes de IA). | Conjunto de integrações fortemente inclinado ao perfil técnico/dev. Falta integração popular no Brasil como Telegram (`#247`) ou importação simples via CSV (`#238`). |
| **Legal e Onboarding** | Páginas `TermosPage.tsx` e `PrivacidadePage.tsx`, checklist de onboarding em 3 passos (`OnboardingChecklist.tsx`: capacidade, tarefa, plano). | `TermosPage` está desatualizado (cita só Google e GitHub; não cita Slack, Notion, MCP nem regras comerciais/CDC). Falta central de ajuda (`#273`). |

### 2.2. Parcialmente implementado
- **Aplicativo Mobile:** Android existe e tem workflow de release de APK (`android-release.yml`), mas faltam leitura offline do dia (`#245`), widget Android (`#244`), decisão de paridade de calendário/histórico (`#246`) e publicação oficial na Google Play Store (não verificada). **iOS** está apenas estruturado em KMP e não validado — na prática, indisponível para usuários de iPhone.
- **Confiabilidade da Interface Web:** Existe tratamento global de exceções no backend (`ApiExceptionHandler`), mas **não existe Error Boundary no React** (`#234`): qualquer erro de renderização derruba o aplicativo inteiro com tela branca.
- **Acessibilidade:** Há compromisso com WCAG AA e testes de contraste de tokens, mas faltam testes automatizados de acessibilidade em CI (`#243`).
- **Observabilidade:** Regras Prometheus e painel Grafana existem no repo (`infra/observabilidade/`), mas exigem cópia manual para um repositório externo (`vps-infra`) e não há evidência verificável de alertas ativos em produção para todos os fluxos críticos.

### 2.3. Planejado (issues abertas no GitHub — 23 no total)
- **Produto/UX:** Ajuda ao usuário (`#273`), explicação do plano (`#231`), modo foco (`#230`), busca/Ctrl+K (`#229`), PWA com notificações (`#228`), resumo por e-mail (`#227`), importação CSV/Todoist (`#238`), ações em lote (`#239`), templates com subtarefas (`#240`), Pomodoro (`#241`), marcos discretos (`#242`), bot Telegram (`#247`).
- **Segurança/Confiabilidade/Perf:** Error boundary (`#234`), medir consultas e N+1 (`#235`), verificação de e-mail (`#236`), gestão de sessões (`#237`), testes de a11y (`#243`).
- **Mobile:** Widget Android (`#244`), leitura offline (`#245`), paridade calendário/histórico (`#246`).
- **Comercial:** Caderno exploratório de cobrança via tiers no MCP (`#271`).

### 2.4. Inexistente (e crítico para um produto comercial)
- **Camada de Monetização / Billing:** Não existe conceito de `tier`/plano de conta no modelo de `Usuario`, nem checkout, assinatura, webhook de pagamento (Stripe/Mercado Pago/Asaas/Google Play Billing), controle de limites de plano ou página de preços.
- **Landing Page / Aquisição:** O produto abre direto em login/cadastro; não há evidência de landing page explicando o diferencial do motor de planejamento, demonstração interativa ou fluxo de conversão.
- **Analytics de Produto e Funil:** Não há telemetria de produto (ativação, geração do 1º plano, aprovação, execução do 1º bloco, retenção D1/D7/D30). Sem isso, o PO fica cego após o lançamento.
- **Canal de Suporte e Feedback In-App:** Não existe botão de reportar bug/pedir ajuda nem base de conhecimento (`#273`).
- **Push Notifications / Lembretes Ativos:** Sem PWA com notificações (`#228`), sem e-mail diário (`#227`) e sem notificação push nativa verificada, o app depende de o usuário lembrar de abri-lo (exceto se conectar Slack).

---

## 3. Produto, Proposta de Valor e Público-Alvo

### 3.1. Qual problema resolve?
Resolve a **paralisia de decisão diária** de quem tem múltiplas frentes (trabalho, estudos, projetos pessoais), prazos concorrentes e tempo limitado. Em vez de entregar mais uma "lista infinita de tarefas atrasadas", o Rotina traduz **capacidade real disponível** (inclusive descontando compromissos do Google Calendar) + **prazos** + **prioridades** em um **plano diário executável e realista**, avisando honestamente quando algo não cabe.

### 3.2. Avaliação crítica da Proposta de Valor
- **O ponto forte real:** O posicionamento em `PRODUCT.md` — *"O plano é o produto; sugerir, nunca impor; honestidade sobre o tempo"* — é **excelente e raro**. Ele posiciona o Rotina muito mais próximo de **Motion / Reclaim.ai / Sunsama** (ferramentas caras em dólar) do que de um checklist genérico.
- **O risco oculto (crítica do PO):** Na prática, o app acumulou **12 superfícies diferentes** (Tarefas, Decidir, Projetos, Objetivos, Plano do Dia, Hábitos, Capacidade Semanal, Janelas de Horário, Calendário, Histórico, Tags, Integrações GitHub/Slack/Notion/Google/MCP). Um usuário novo que só queria organizar sua semana pode sentir que precisa "configurar um ERP pessoal" antes de ver valor.

### 3.3. Público-Alvo Recomendado (Foco Brasil)
Atualmente não há público externo definido. Com base nas funcionalidades já construídas e na realidade do mercado brasileiro, o **público inicial mais aderente (beachhead)** não é o público genérico de "beber água e meditar", mas sim:
1. **Primário (Beachhead):** Desenvolvedores, profissionais de tecnologia, estudantes de computação/engenharia e trabalhadores do conhecimento (freelancers/remotos) no Brasil que conciliam trabalho + estudos + projetos paralelos, já usam Google Calendar/GitHub/Notion/Slack e se frustram com listas infinitas ou com preços em dólar (Motion/Sunsama).
2. **Secundário (Expansão):** Estudantes de alta carga (concurseiros, vestibulandos, pós-graduação) e profissionais autônomos que precisam encaixar blocos de estudo/entrega em janelas de horário limitadas.

---

## 4. Análise de Experiência do Usuário (UX) e Fricções

| Dimensão | Situação Atual (Baseada no Código) | Pontos de Fricção e Risco de Abandono |
|---|---|---|
| **Experiência Inicial e Onboarding** | Contas novas nascem com capacidade padrão seg–sex 4h. `OnboardingChecklist.tsx` guia 3 passos: configurar capacidade, criar tarefa, gerar plano. | **Fricção alta:** o usuário cai em uma tela de Tarefas vazia e precisa entender conceitos próprios ("capacidade", "duração", "prazo", "gerar plano", "aprovar rascunho") sem exemplos guiados ou plano demonstrativo. Se não gerar e aprovar o 1º plano nos primeiros 3 minutos, abandona. |
| **Organização e Arquitetura de Informação** | Navegação "tarefas-primeiro" com plano sob demanda + 10+ seções secundárias. | **Sobrecarga cognitiva:** "Decidir", "Objetivos", "Projetos", "Reservas de Projeto", "Hábitos", "Tags", "Janelas de Horário" competem pela atenção no início. Falta revelação progressiva (*progressive disclosure*). |
| **Confiança no Algoritmo** | O motor gera o plano e sinaliza conflitos, mas não explica o raciocínio de alocação (`#231`). | **Desconfiança:** quando um algoritmo agenda algo para quinta-feira sem explicar o porquê, usuários tendem a achar que o sistema "errou" e voltam para planilhas ou papel. |
| **Execução e Retenção Diária** | Timer de execução + XP leve. Bug aberto em hábitos não temporais (`#274`). Sem modo foco (`#230`) e sem lembretes nativos web/e-mail (`#227`, `#228`). | **Abandono silencioso (D3–D7):** sem lembrete diário (e-mail/push/PWA) e com fricção para executar hábitos simples, o usuário esquece de abrir o app no 3º dia. |
| **Resiliência da UI** | Sem Error Boundary por rota (`#234`). | **Perda imediata de confiança:** uma única exceção JS transforma o app em tela branca. |
| **Acessibilidade** | Compromisso WCAG AA e testes de contraste nos tokens, temas claro/escuro. | Bom alicerce, mas sem auditoria/testes automáticos de a11y em CI (`#243`). |

---

## 5. Oportunidades de Simplificação

1. **Esconder complexidade no 1º acesso (Progressive Disclosure):** No primeiro login, o usuário deve ver apenas o loop essencial: **Tarefas → Capacidade → Plano do Dia → Executar**. Módulos avançados (Objetivos, Reservas de Projeto, GitHub, MCP, Notion, Slack) devem ficar agrupados sob "Avançado / Integrações" ou ser apresentados após o primeiro plano aprovado.
2. **Não competir com RPGs de hábito:** Manter o princípio de XP discreto. Não investir em avatares, lojas virtuais ou mecânicas complexas de jogo — o diferencial é planejamento realista, não entretenimento.
3. **Unificar a porta de entrada do dia:** Garantir que quem abre o app às 08h saiba em 2 segundos qual é o próximo bloco a executar (alinhado ao Modo Foco `#230` e explicação do plano `#231`).

---

## 6. Classificação e Priorização de Oportunidades

### Essenciais (Sem isso, não lançar ao público)
1. **Corrigir bug de hábitos não temporais (`#274`)** — *Impacto: Alto | Esforço: Baixo.* Quebra um fluxo visível logo nos primeiros usos.
2. **Error Boundary por rota (`#234`)** — *Impacto: Alto | Esforço: Baixo.* Impede tela branca em produção.
3. **Verificação de e-mail no cadastro (`#236`) + gestão de sessões ativas (`#237`)** — *Impacto: Alto (Segurança/Confiança) | Esforço: Médio.* Evita contas falsas, perda de acesso por erro de digitação e risco de conta comprometida.
4. **Atualização jurídica e LGPD completa (`TermosPage` + `PrivacidadePage` + identificação do controlador/DPO)** — *Impacto: Alto (Legal) | Esforço: Baixo.* Termos atuais omitem Slack, Notion, MCP e cláusulas comerciais.
5. **Onboarding guiado até o 1º plano aprovado (Time-to-Value < 3 min) + Ajuda contextual (`#273`)** — *Impacto: Crítico na ativação | Esforço: Médio.* Sem isso, a maioria dos visitantes não entende o valor do motor de planejamento.
6. **Telemetria básica de produto (funil de ativação/retenção, respeitando LGPD)** — *Impacto: Alto | Esforço: Baixo-Médio.* Impossível gerir produto e monetização sem medir ativação e D7.

### Importantes (Essenciais para retenção e MVP comercial)
1. **Explicabilidade do plano ("Por que este bloco caiu hoje?" — `#231`)** — *Impacto: Alto na confiança/retenção | Esforço: Médio.* Diferenciador direto frente a caixas-pretas de IA.
2. **Canal de retorno diário sem fricção: PWA instalável com lembretes (`#228`) e/ou resumo diário por e-mail (`#227`)** — *Impacto: Crítico na retenção D7/D30 | Esforço: Médio.*
3. **Modo Foco + Pomodoro no timer (`#230`, `#241`)** — *Impacto: Alto no uso diário | Esforço: Baixo-Médio.* Fecha o ciclo "planejar → executar".
4. **Importação de tarefas via CSV / Todoist (`#238`)** — *Impacto: Médio-Alto na aquisição | Esforço: Baixo-Médio.* Reduz custo de migração de usuários vindos do Todoist/TickTick.
5. **Auditoria de consultas e N+1 (`#235`)** — *Impacto: Alto na escalabilidade | Esforço: Médio.* Previne lentidão quando houver dezenas/centenas de usuários simultâneos.
6. **Camada de tiers/planos no backend + validação de pagamento (WTP)** — *Impacto: Crítico comercial | Esforço: Médio-Alto.* Pré-requisito para gerar receita.

### Opcionais (Crescimento pós-validação)
1. **Widget Android (`#244`) e leitura offline mobile (`#245`)** — Excelentes para retenção mobile, mas só justificam esforço após validar retenção na web/Android básico.
2. **Paleta de comandos Ctrl+K (`#229`), ações em lote (`#239`) e modelos de tarefas (`#240`)** — Valorizados por *power users* (potenciais pagantes Pro).
3. **Bot do Telegram (`#247`) ou captura rápida via mensageiro** — Forte no Brasil para captura de tarefas sem abrir o app.
4. **Testes automatizados de acessibilidade em CI (`#243`)** — Boa prática contínua.

### Não recomendadas no momento (Justificativa)
1. **App iOS nativo/validado agora:** Custo alto de conta Apple Developer (US$ 99/ano), hardware/CI macOS, revisão na App Store e manutenção paralela antes mesmo de validar retenção e disposição de pagamento no Web + Android. **Alternativa:** PWA responsivo bem polido para iPhone.
2. **Gamificação estilo RPG (avatares, batalhas, moedas, ranking social):** Desvia do diferencial real (planejamento automático) e coloca o produto em guerra perdida contra Habitica e Finch.
3. **IA generativa cara baseada em LLM por requisição no plano gratuito:** Custo variável alto em dólar com risco de margem negativa antes de existir receita. O motor determinístico atual é mais rápido, previsível, explicável e barato de operar.
4. **Planos corporativos/B2B complexos (gestão de times, permissões RBAC de empresa):** O produto hoje é 100% desenhado para produtividade individual; forçar B2B agora destruiria o foco.
