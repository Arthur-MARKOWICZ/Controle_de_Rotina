import { useState } from 'react'

import { InlineAlert } from '../feedback/InlineAlert'
import { avisoAtivo, gravarAvisoLigado, suportaNotificacao } from './preferenciaAviso'

export function ControleAvisoBloco() {
  const suportado = suportaNotificacao()
  const [ligado, setLigado] = useState(avisoAtivo)
  const [erro, setErro] = useState<string | null>(null)

  async function alternar(marcar: boolean) {
    setErro(null)
    try {
      if (marcar) {
        const permissao = await Notification.requestPermission()
        if (permissao === 'denied') {
          setErro('Notificações bloqueadas. Libere nas configurações do site no navegador e marque de novo.')
        }
        if (permissao !== 'granted') return
      }
      gravarAvisoLigado(marcar)
      setLigado(marcar)
    } catch {
      setErro('Não foi possível ativar o aviso. Tente de novo.')
    }
  }

  return (
    <section className="card perfil-card perfil-card--estreito" aria-labelledby="perfil-aviso-titulo">
      <h2 id="perfil-aviso-titulo" className="perfil-card__titulo">
        Avisos
      </h2>
      <p className="perfil-card__descricao">
        Vale só para este aparelho e só funciona com o app aberto. O título da tarefa pode aparecer na tela bloqueada.
      </p>
      <label className="auth-lembrar">
        <input
          type="checkbox"
          checked={ligado}
          disabled={!suportado}
          onChange={(event) => void alternar(event.target.checked)}
        />
        Avisar no início de cada bloco do plano
      </label>
      {suportado ? null : (
        <p className="perfil-card__descricao">
          Este navegador não oferece notificações. No iPhone, instale o app (Adicionar à Tela de Início) e abra por ele.
        </p>
      )}
      {erro ? <InlineAlert>{erro}</InlineAlert> : null}
    </section>
  )
}
