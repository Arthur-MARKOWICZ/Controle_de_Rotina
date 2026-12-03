import { ThemePreferenceField } from '../../../theme/ThemePreferenceField'
import { PerfilSubpagina } from './PerfilSubpagina'

/** /perfil/aparencia: tema. */
export function PerfilAparenciaPage() {
  return (
    <PerfilSubpagina titulo="Aparência" descricao="Escolha o tema do app.">
      <section className="card perfil-card perfil-card--aparencia perfil-card--estreito">
        <ThemePreferenceField />
      </section>
    </PerfilSubpagina>
  )
}
