import { Link } from 'react-router-dom'

import { PaginaLegal } from './PaginaLegal'

export function TermosPage() {
  return (
    <PaginaLegal titulo="Termos de uso" atualizadoEm="2 de dezembro de 2026">
      <p>
        Ao criar uma conta ou usar o Controle de Rotina (&quot;Rotina&quot;), você concorda com estes
        termos.
      </p>

      <h2>O que é o Rotina</h2>
      <p>
        O Rotina é um assistente de planejamento: você informa o que precisa fazer, quanto tempo
        estima e até quando, e ele sugere um plano que você aprova ou ajusta. Os pontos de XP são um
        recurso de motivação e não têm valor monetário.
      </p>

      <h2>Sua conta</h2>
      <ul>
        <li>Você é responsável por manter sua senha em segurança e pelo que acontece na sua conta.</li>
        <li>Informe dados verdadeiros e mantenha o e-mail atualizado.</li>
        <li>Você pode excluir sua conta a qualquer momento em Perfil → Seus dados.</li>
      </ul>

      <h2>Uso aceitável</h2>
      <p>
        Não use o Rotina para violar a lei, tentar acessar contas ou dados de outras pessoas, sobrecarregar o
        serviço ou burlar limites de uso.
      </p>

      <h2>Integrações com terceiros</h2>
      <p>
        As integrações com o Google Calendar e o GitHub são opcionais e dependem de serviços de
        terceiros, sujeitos aos termos de cada um. Elas só acessam o que você autorizar e podem ser
        desconectadas a qualquer momento. Como é a sua conta no serviço de terceiro, você responde
        pelo conteúdo que cria lá por meio do Rotina, como eventos e issues.
      </p>

      <h2>Seu conteúdo</h2>
      <p>
        O que você cadastra continua sendo seu. Você nos autoriza apenas a guardar e processar esse
        conteúdo para fazer o Rotina funcionar, como descrito na{' '}
        <Link to="/privacidade">política de privacidade</Link>.
      </p>

      <h2>Disponibilidade e responsabilidade</h2>
      <p>
        O Rotina é oferecido &quot;como está&quot;. Fazemos o possível para mantê-lo no ar e seguro, mas não
        garantimos que funcione sem interrupções nem que os planos sugeridos atendam ao que você
        precisa. Os planos são sugestões, e a decisão final é sua. Na extensão permitida pela lei, não
        respondemos por prejuízos decorrentes de prazos perdidos, falhas de sincronização ou
        indisponibilidade do serviço. Recomendamos que você mantenha cópia de dados importantes; a
        exportação em Perfil ajuda nisso.
      </p>

      <h2>Mudanças</h2>
      <p>
        Podemos alterar estes termos. Mudanças relevantes terão a data no topo atualizada. Continuar
        usando o Rotina depois disso significa que você aceita a nova versão.
      </p>

      <h2>Lei aplicável</h2>
      <p>Estes termos seguem as leis do Brasil.</p>
    </PaginaLegal>
  )
}
