# Estratégia de Negócio — Controle de Rotina ("Rotina")

**Data:** 24 de dezembro de 2026  
**Mercado prioritário:** Brasil  
**Responsáveis:** Product Owner (PO) + Analista de Mercado | Controle de Rotina

---

## 1. Posicionamento e Proposta de Valor

### Declaração de Posicionamento
> Para **desenvolvedores, estudantes de tecnologia e profissionais do conhecimento no Brasil** que acumulam trabalho, estudos e projetos paralelos e se cansaram de listas de tarefas infinitas e atrasadas, o **Rotina** é um **assistente de planejamento automático baseado na sua capacidade real** que transforma prazos, prioridades e compromissos do calendário em um plano diário executável que você revisa e aprova. Diferente de apps simples de checklist/hábitos (que só listam pendências) e de ferramentas estrangeiras de auto-agendamento (que custam R$ 100–280/mês em dólar), o Rotina é **transparente, em português, acessível em reais e integrado ao ecossistema técnico (Google Calendar, GitHub, Notion, Slack e MCP)**.

### Pilares da Proposta de Valor
1. **O plano é o produto:** sair da lista caótica para um dia realista em menos de 3 minutos.
2. **Sugerir, nunca impor:** controle humano explícito (aprovação e explicação de cada bloco), sem a sensação de "caixa-preta" de apps de IA.
3. **Honestidade sobre o tempo:** alertar antecipadamente quando não cabe até o prazo, eliminando a culpa crônica das listas vermelhas.
4. **Preço justo e transparente em Reais:** sem dark patterns, sem anúncios e sem cobrança surpresa.

---

## 2. Modelo de Negócio

- **Estrutura principal:** SaaS B2C Freemium + Assinatura **Rotina Pro** (R$ 19,90–24,90/mês ou R$ 149–189/ano; plano estudante com 40–50% de desconto) + **Passe Fundador** limitado no lançamento para validação de caixa e disposição de pagamento.
- **Vantagem econômica estrutural (Unit Economics):** Como o motor de planejamento é **determinístico** (sem chamadas caras de LLM por geração de plano), o custo marginal por usuário ativo na VPS/PostgreSQL é baixíssimo. Isso permite sustentar um plano gratuito generoso para aquisição orgânica e manter margem bruta alta (> 85% descontando taxas de gateway e impostos — **[Estimativa]**) com preços acessíveis ao poder de compra brasileiro.
- **Sequência disciplinada:** Primeiro provar ativação e retenção D14 no beta fechado → depois validar disposição de pagamento (Fake Door + Passe Fundador) → só então investir na infraestrutura completa de billing recorrente.

---

## 3. Estratégia de Aquisição dos Primeiros Usuários (0 → 300 usuários no Brasil)

*Sem verba de mídia paga inicialmente; foco 100% em canais orgânicos de alta afinidade com o público beachhead (tech/devs/estudantes de TI e alta carga).*

1. **Construção em público e lançamento técnico no Brasil (Semana 4 e Semana 12):**
   - Publicação detalhada no **TabNews** e **r/brdev** contando o problema real (por que listas de tarefas falham quando você concilia trabalho + estudos + side projects), a arquitetura do motor de planejamento por capacidade e o suporte a GitHub + Notion + MCP.
   - Postagens no **LinkedIn** e **X/Twitter** com vídeo curto (30–45s) mostrando na tela: *"Tenho 12 tarefas, 4h livres por dia e 3 reuniões no Google Calendar → 1 clique → plano da semana aprovado"*.
2. **Conteúdo comparativo de busca (SEO / fundo de funil):**
   - Páginas simples no site: *"Alternativa brasileira e acessível ao Motion e Sunsama"* e *"Como migrar suas tarefas do Todoist ou Notion para um plano diário automático"*.
3. **Comunidades de estudo e produtividade (Expansão secundária):**
   - Grupos de Discord/Telegram de programação, faculdades de computação, pós-graduação e concursos públicos — oferecendo templates prontos de rotina de estudo (após `#240`).
4. **Loop de indicação simples (Etapa 3):**
   - "Indique um amigo e ambos ganham 30 dias de Rotina Pro" (funciona bem em turmas de faculdade e times de dev).
5. **Descoberta orgânica mobile (Etapa 4):**
   - Publicação na Google Play Store otimizada para termos de busca em português (*"planejador de rotina"*, *"organizar dia automaticamente"*, *"time blocking português"*).

---

## 4. Estratégia de Retenção (O Verdadeiro Desafio da Categoria)

Apps de produtividade raramente morrem por falta de cadastro; morrem entre o **Dia 2 e o Dia 14**. O plano de retenção ataca 4 causas raiz:

| Causa de abandono | Contra-medida concreta no Rotina | Métrica-alvo (Hipótese) |
|---|---|---|
| Não entendeu o valor no 1º acesso | Onboarding guiado até o **1º plano aprovado em < 3 min** + simplificação progressiva do menu | >= 50% dos cadastros aprovam o 1º plano no Dia 0 |
| Não confia no plano gerado | **Explicabilidade por bloco (`#231`)** mostrando prazo, prioridade e capacidade | >= 60% dos planos gerados são aprovados sem descarte |
| Esquece de abrir o app pela manhã | **Resumo diário por e-mail (`#227`)** e/ou **PWA com lembretes (`#228`)** + Slack | Retenção D7 >= 25% e D30 >= 12% entre ativados |
| Culpa ao atrasar 1 dia | Replanejamento leve em 1 clique sem punição visual agressiva + XP discreto que celebra o que foi feito | >= 3 planos aprovados por semana por usuário retido |

---

## 5. Diferenciação Competitiva Defensável

1. **Fosso de Produto:** Motor de planejamento determinístico + explicável + ciente de ocupação do Google Calendar e janelas de horário — muito acima de checklists simples e muito mais transparente/barato que IA caixa-preta.
2. **Fosso de Ecossistema Técnico:** Combinação única no Brasil de **GitHub (issues/webhooks) + Notion + Slack + Google Calendar + Servidor MCP para agentes de IA**.
3. **Fosso Local (Brasil):** Idioma nativo, fuso/hábitos locais, cobrança em Reais (inclusive Pix), conformidade clara com LGPD e CDC.
