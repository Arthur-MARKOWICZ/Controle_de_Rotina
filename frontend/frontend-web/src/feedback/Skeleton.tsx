type SkeletonVariant =
  | 'plano-blocos'
  | 'tarefas-lista'
  | 'capacidade-grade'
  | 'calendario-grade'
  | 'historico-metricas'
  | 'historico-calibracao'
  | 'perfil-secoes'
  | 'repositorios'
  | 'projeto-hub'

const VARIANT_ROWS: Record<SkeletonVariant, number> = {
  'plano-blocos': 3,
  'tarefas-lista': 4,
  'capacidade-grade': 7,
  'calendario-grade': 7,
  'historico-metricas': 4,
  'historico-calibracao': 2,
  'perfil-secoes': 3,
  repositorios: 3,
  'projeto-hub': 3,
}

type SkeletonProps = {
  variant: SkeletonVariant
}

export function Skeleton({ variant }: SkeletonProps) {
  const rows = VARIANT_ROWS[variant]
  return (
    <div
      className={`skeleton skeleton--${variant}`}
      aria-busy="true"
      aria-live="polite"
      role="status"
    >
      <span className="visually-hidden">Carregando…</span>
      {Array.from({ length: rows }, (_, index) => (
        <div key={index} className="skeleton__item" />
      ))}
    </div>
  )
}
