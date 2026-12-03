import { useEffect, useState } from 'react'

import type { XpProgresso } from '../../../xp/types'
import { ApiError, type UsuarioResponse } from '../../api/authApi'
import { atualizarMe, buscarMe } from '../../api/meApi'

export function progressoDe(usuario: UsuarioResponse): XpProgresso {
  return {
    xpTotal: usuario.xpTotal,
    nivel: usuario.nivel,
    xpNoNivel: usuario.xpNoNivel,
    xpParaProximoNivel: usuario.xpParaProximoNivel,
  }
}

/** Carrega `/me` uma vez. `setMe` mantém a tela em dia depois de salvar. */
export function useMe() {
  const [me, setMe] = useState<UsuarioResponse | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState<string | null>(null)

  useEffect(() => {
    let ativo = true
    buscarMe()
      .then((dados) => ativo && setMe(dados))
      .catch(() => ativo && setErro('Não foi possível carregar o perfil.'))
      .finally(() => ativo && setCarregando(false))
    return () => {
      ativo = false
    }
  }, [])

  return { me, setMe, carregando, erro }
}

/** Envio de `PATCH /me` com o mapeamento de erros que Conta e Segurança compartilham. */
export function useEnvioPerfil(aoSalvar: (atualizado: UsuarioResponse) => void) {
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [sucesso, setSucesso] = useState<string | null>(null)

  async function enviar(corpo: Parameters<typeof atualizarMe>[0]): Promise<boolean> {
    setErro(null)
    setSucesso(null)
    setEnviando(true)
    try {
      aoSalvar(await atualizarMe(corpo))
      setSucesso('Perfil atualizado com sucesso.')
      return true
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        setErro('Senha atual incorreta.')
      } else if (error instanceof ApiError && error.status === 409) {
        setErro(error.message || 'Este email já está cadastrado.')
      } else {
        setErro('Não foi possível atualizar o perfil. Tente novamente.')
      }
      return false
    } finally {
      setEnviando(false)
    }
  }

  return { enviar, enviando, erro, sucesso, setErro, setSucesso }
}
