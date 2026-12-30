import { PaginaLegal } from './PaginaLegal'

export function PrivacidadePage() {
  return (
    <PaginaLegal titulo="Política de privacidade" atualizadoEm="24 de dezembro de 2026">
      <p>
        O Controle de Rotina (&quot;Rotina&quot;) é um assistente que monta o plano do seu dia a partir das
        tarefas, prazos e hábitos que você cadastra. Esta página explica quais dados o Rotina guarda,
        para quê e como você pode removê-los.
      </p>

      <h2>Dados que guardamos</h2>
      <ul>
        <li>
          <strong>Conta:</strong> nome, e-mail e senha. A senha é guardada apenas como hash; nunca em
          texto legível.
        </li>
        <li>
          <strong>Conteúdo que você cria:</strong> tarefas, projetos, objetivos, hábitos, tags,
          planos, histórico de execução, pontos de XP e marcos de constância.
        </li>
        <li>
          <strong>Integração com o Google Calendar</strong> (opcional): o token de acesso offline
          (refresh token) que o Google entrega ao autorizar. Ele é guardado cifrado. Também
          guardamos o vínculo entre cada tarefa com prazo e o evento correspondente no calendário.
        </li>
        <li>
          <strong>Desconto de compromissos</strong> (opcional): a janela diária que você escolher e o
          total de minutos ocupados de cada dia dentro dela. Não guardamos título, participantes,
          descrição nem horários dos seus eventos.
        </li>
        <li>
          <strong>Integração com o GitHub</strong> (opcional): o identificador da instalação do
          GitHub App, os repositórios que você liga a projetos e as issues vinculadas às tarefas.
        </li>
        <li>
          <strong>Integração com o Slack</strong> (opcional): o identificador do workspace e do seu
          usuário no Slack, a credencial do bot (guardada cifrada) e o destino que você escolheu.
        </li>
        <li>
          <strong>Integração com o Notion</strong> (opcional): o token da sua integração interna
          (guardado cifrado) e o identificador de cada página importada, para não duplicar tarefas.
        </li>
      </ul>

      <h2>Como usamos os dados</h2>
      <p>
        Usamos os dados apenas para fazer o Rotina funcionar: gerar e exibir seu plano, calcular
        capacidade e XP e executar as integrações que você ativou. Não vendemos nem compartilhamos
        seus dados com terceiros para publicidade, e não usamos os dados do Google ou do GitHub para
        treinar modelos de inteligência artificial.
      </p>

      <h2>Google Calendar</h2>
      <p>
        Ao conectar o Google Calendar, o Rotina pede o acesso{' '}
        <code>calendar.app.created</code>. Esse acesso permite ler e alterar somente calendários
        criados pelo próprio Rotina. Só com ele, o app não consegue ver nem alterar seus outros
        calendários e eventos.
      </p>
      <p>
        Se você ativar &quot;Descontar compromissos&quot;, o Rotina pede também, de forma opcional, o acesso{' '}
        <code>calendar.events.owned.readonly</code>. Esse acesso permite ler, sem alterar, os eventos das
        agendas que são suas. O Rotina lê apenas a agenda principal, nos próximos 30 dias, e pede ao
        Google somente os horários e a situação de cada evento (como livre, cancelado ou convite
        recusado). O resultado é o total de minutos ocupados por dia dentro da janela que você escolheu.
        Os totais de dias que já passaram continuam guardados até você desativar o desconto, mudar a
        janela ou desconectar.
      </p>
      <p>
        O Rotina cria um calendário próprio e espelha nele as tarefas que têm prazo. O uso e a
        transferência de informações recebidas das APIs do Google seguem a{' '}
        <a
          href="https://developers.google.com/terms/api-services-user-data-policy"
          target="_blank"
          rel="noreferrer"
        >
          Política de Dados do Usuário dos Serviços de API do Google
        </a>
        , incluindo os requisitos de Uso Limitado.
      </p>

      <h2>GitHub</h2>
      <p>
        Ao instalar o GitHub App do Rotina, ele acessa somente os repositórios que você liberar. Ele
        lê metadados dos repositórios e das issues, cria issues a partir de tarefas quando você pede
        e recebe avisos (webhooks) de issues abertas ou fechadas para sugerir ou concluir tarefas.
      </p>

      <h2>Slack</h2>
      <p>
        Se você conectar o Slack, os títulos e as durações das tarefas e hábitos do plano do dia são
        enviados ao Slack, uma vez por dia, por mensagem direta ou no canal que você escolher. Quem
        participa do canal consegue ler o resumo. Sem a conexão, nada é enviado.
      </p>

      <h2>Resumo diário por e-mail</h2>
      <p>
        O resumo diário por e-mail é opcional e começa desligado. Se você ligar em Perfil → Conta, os
        títulos e as durações do plano do dia e os títulos das tarefas atrasadas são enviados ao e-mail
        da sua conta, pelo provedor de envio Resend. Você pode desligar na mesma tela; trocar o e-mail
        da conta ou redefinir a senha pelo link também desliga.
      </p>

      <h2>Notion</h2>
      <p>
        Se você conectar o Notion, o token que você colar é guardado cifrado. Quando você pede uma
        prévia ou importação, o Rotina lê as bases compartilhadas com a sua integração e, da base
        escolhida, o título, o prazo, a estimativa e a conclusão de cada linha, conforme as colunas
        que você indicar. O Rotina não escreve no Notion nem lê o corpo das páginas.
      </p>

      <h2>Relatórios de falha do app Android</h2>
      <p>
        O app Android envia relatórios de falha ao Sentry (Functional Software, Inc.) quando fecha
        inesperadamente. Os relatórios contêm dados técnicos do aparelho e da falha (modelo, versão
        do Android e do app, pilha de execução), sem o conteúdo das suas tarefas ou hábitos
        e sem tokens de sessão. Além disso, o app consulta a API pública do GitHub (api.github.com),
        no máximo uma vez por dia, para saber se há versão nova; o GitHub recebe o endereço IP e a
        versão instalada do app.
      </p>

      <h2>Retenção e exclusão</h2>
      <ul>
        <li>
          Você pode <strong>desconectar</strong> o Google Calendar ou o GitHub a qualquer momento em
          Perfil → Integrações. Ao desconectar, o Rotina revoga o acesso e apaga os vínculos
          guardados; no Google, o calendário criado pelo app é removido.
        </li>
        <li>
          <strong>Desativar o desconto</strong> de compromissos apaga a janela e os minutos guardados,
          mas não retira a permissão de leitura no Google: para revogá-la, desconecte o Google
          Calendar.
        </li>
        <li>
          Você pode <strong>exportar todos os seus dados</strong> e <strong>excluir sua conta</strong>{' '}
          em Perfil → Seus dados. A exclusão apaga a conta e o conteúdo associado, e desinstala as
          integrações.
        </li>
        <li>
          Você também pode revogar o acesso diretamente no Google (Conta Google → Segurança → Acesso
          de terceiros) ou no GitHub (Settings → Applications).
        </li>
        <li>
          Desconectar o Slack apaga a credencial guardada e para os envios. O app continua instalado
          no workspace e pode ser removido lá.
        </li>
        <li>
          Desconectar o Notion apaga o token guardado. As tarefas já importadas continuam na sua
          conta; a integração pode ser removida no Notion.
        </li>
      </ul>

      <h2>Segurança</h2>
      <p>
        O acesso ao Rotina usa HTTPS. Senhas são guardadas com hash e tokens das integrações são
        cifrados no banco de dados. Nenhum sistema é totalmente imune a falhas; se houver um incidente
        que afete seus dados, avisaremos você.
      </p>

      <h2>Seus direitos</h2>
      <p>
        Conforme a Lei Geral de Proteção de Dados (LGPD), você pode acessar, corrigir, exportar e
        excluir seus dados. As telas de Perfil permitem fazer isso sem precisar falar com ninguém.
      </p>

      <h2>Mudanças nesta política</h2>
      <p>
        Se esta política mudar de forma relevante, a data no topo desta página será atualizada.
      </p>
    </PaginaLegal>
  )
}
