import { DownloadSimpleIcon, TrashIcon } from '@phosphor-icons/react'
import { useCallback, useRef, useState } from 'react'

import { InlineAlert } from '../../../feedback/InlineAlert'
import { ApiError } from '../../api/authApi'
import { excluirConta, exportarDados } from '../../api/meApi'
import { ExcluirContaDialog } from '../../components/ExcluirContaDialog'
import { encerrarSessaoContaExcluida } from '../../session/tokenStore'
import { PerfilSubpagina } from './PerfilSubpagina'

/** Dispara o download de um Blob no navegador. */
function baixarArquivo(blob: Blob, nomeArquivo: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = nomeArquivo
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

/** Exportar dados e excluir conta (LGPD). */
export function PerfilDadosPage() {
  const exportandoRef = useRef(false)
  const [exportando, setExportando] = useState(false)
  const [erroExport, setErroExport] = useState<string | null>(null)
  const [dialogAberto, setDialogAberto] = useState(false)
  const [excluindo, setExcluindo] = useState(false)
  const [erroSenha, setErroSenha] = useState<string | null>(null)
  const [erroExclusao, setErroExclusao] = useState<string | null>(null)

  async function exportar() {
    if (exportandoRef.current) {
      return
    }
    exportandoRef.current = true
    setExportando(true)
    setErroExport(null)
    try {
      const { blob, nomeArquivo } = await exportarDados()
      baixarArquivo(blob, nomeArquivo)
    } catch (error) {
      setErroExport(
        error instanceof ApiError && error.message
          ? error.message
          : 'Não foi possível exportar seus dados. Tente novamente.',
      )
    } finally {
      exportandoRef.current = false
      setExportando(false)
    }
  }

  const fecharDialog = useCallback(() => {
    setDialogAberto(false)
    setErroSenha(null)
    setErroExclusao(null)
  }, [])

  async function confirmarExclusao(senhaAtual: string) {
    setExcluindo(true)
    setErroSenha(null)
    setErroExclusao(null)
    try {
      await excluirConta(senhaAtual)
      encerrarSessaoContaExcluida()
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        setErroSenha('Senha atual incorreta.')
      } else {
        setErroExclusao('Não foi possível excluir a conta. Tente novamente.')
      }
      setExcluindo(false)
    }
  }

  return (
    <PerfilSubpagina titulo="Seus dados" descricao="Exporte ou apague tudo que você registrou.">
    <section className="card perfil-card perfil-card--dados perfil-card--estreito" aria-labelledby="perfil-dados-titulo">
      <h2 id="perfil-dados-titulo" className="perfil-card__titulo">
        Exportar
      </h2>
      <p className="perfil-card__descricao">
        Baixe uma cópia de tudo que você registrou, em JSON.
      </p>
      <button
        type="button"
        className="btn btn--secondary"
        onClick={() => void exportar()}
        disabled={exportando}
        aria-busy={exportando}
      >
        <DownloadSimpleIcon aria-hidden />
        {exportando ? 'Exportando…' : 'Exportar meus dados'}
      </button>
      {erroExport ? <InlineAlert>{erroExport}</InlineAlert> : null}

      <div className="perfil-perigo">
        <h3 className="perfil-perigo__titulo">Excluir conta</h3>
        <p className="perfil-card__descricao">
          Apaga a conta e todos os dados para sempre. Não dá para desfazer.
        </p>
        <button type="button" className="btn btn--ghost btn--danger" onClick={() => setDialogAberto(true)}>
          <TrashIcon aria-hidden />
          Excluir conta
        </button>
      </div>

      <ExcluirContaDialog
        open={dialogAberto}
        ocupado={excluindo}
        erroSenha={erroSenha}
        erroGeral={erroExclusao}
        onConfirm={(senha) => void confirmarExclusao(senha)}
        onExportar={() => void exportar()}
        onClose={fecharDialog}
      />
    </section>
    </PerfilSubpagina>
  )
}

