import { LightningIcon } from '@phosphor-icons/react'

import { PerfilSubpagina } from './PerfilSubpagina'
import { progressoDe, useMe } from './usePerfil'

/** /perfil/xp: nível, barra e números do progresso. */
export function PerfilXpPage() {
  const { me, carregando, erro } = useMe()
  const p = me ? progressoDe(me) : null
  const pct = p && p.xpParaProximoNivel > 0 ? Math.min(100, Math.round((p.xpNoNivel / p.xpParaProximoNivel) * 100)) : 0

  return (
    <PerfilSubpagina titulo="Progresso" descricao="Seu nível e quanto falta para o próximo." carregando={carregando} erro={erro}>
      {p ? (
        <section className="card perfil-card perfil-xp-hero" aria-labelledby="perfil-xp-titulo">
          <h2 id="perfil-xp-titulo" className="perfil-xp-hero__rotulo">
            <LightningIcon aria-hidden weight="fill" />
            Nível atual
          </h2>
          <p className="perfil-xp-hero__nivel">Nível {p.nivel}</p>
          <div
            className="perfil-xp__track perfil-xp__track--grande"
            role="progressbar"
            aria-valuemin={0}
            aria-valuemax={p.xpParaProximoNivel}
            aria-valuenow={p.xpNoNivel}
            aria-label={`${p.xpNoNivel} de ${p.xpParaProximoNivel} XP no nível ${p.nivel}`}
          >
            <div className="perfil-xp__fill" style={{ width: `${pct}%` }} />
          </div>
          <dl className="perfil-xp__numeros">
            <div>
              <dt>No nível</dt>
              <dd>
                {p.xpNoNivel} / {p.xpParaProximoNivel} XP
              </dd>
            </div>
            <div>
              <dt>Para o nível {p.nivel + 1}</dt>
              <dd>{Math.max(0, p.xpParaProximoNivel - p.xpNoNivel)} XP</dd>
            </div>
            <div>
              <dt>XP total</dt>
              <dd>{p.xpTotal} XP</dd>
            </div>
          </dl>
        </section>
      ) : null}
    </PerfilSubpagina>
  )
}
