import { Component, type ErrorInfo, type ReactNode } from 'react'

import { InlineAlert } from './InlineAlert'

interface Props {
  children: ReactNode
  /** Pathname atual: mudar descarta o erro exibido. `key` remontaria a lista ao abrir um drawer. */
  caminho?: string
}

export class LimiteDeErro extends Component<Props, { falhou: boolean }> {
  state = { falhou: false }

  static getDerivedStateFromError() {
    return { falhou: true }
  }

  componentDidCatch(erro: unknown, { componentStack }: ErrorInfo) {
    // Só o pathname: a query string pode trazer token.
    console.error('Erro de renderização em', window.location.pathname, erro, componentStack)
  }

  componentDidUpdate(antes: Props, estadoAntes: { falhou: boolean }) {
    // `estadoAntes` evita repetir a tentativa quando o erro nasceu nesta mesma troca de caminho.
    if (estadoAntes.falhou && this.state.falhou && antes.caminho !== this.props.caminho) {
      this.setState({ falhou: false })
    }
  }

  render() {
    if (!this.state.falhou) {
      return this.props.children
    }
    // Só recarregar resolve falha de download: o `lazy` guarda o erro, e após um deploy só o index.html novo conhece os arquivos.
    return (
      <div>
        <InlineAlert>Não foi possível carregar esta tela.</InlineAlert>
        <button type="button" className="btn btn--primary" onClick={() => window.location.reload()}>
          Recarregar
        </button>
      </div>
    )
  }
}
