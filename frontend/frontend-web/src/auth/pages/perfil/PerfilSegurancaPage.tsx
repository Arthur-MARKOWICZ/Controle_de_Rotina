import { useState, type FormEvent } from 'react'

import { InlineAlert } from '../../../feedback/InlineAlert'
import { CampoSenha } from '../../components/CampoSenha'
import { isSenhaForte } from '../../validation/senhaForte'
import { PerfilSubpagina } from './PerfilSubpagina'
import { SessoesAtivas } from './SessoesAtivas'
import { useEnvioPerfil, useMe } from './usePerfil'

/** /perfil/seguranca: troca de senha e sessões ativas. */
export function PerfilSegurancaPage() {
  const { me, setMe, carregando, erro: erroCarga } = useMe()
  const [senhaAtual, setSenhaAtual] = useState('')
  const [novaSenha, setNovaSenha] = useState('')
  const [confirmacao, setConfirmacao] = useState('')
  const envio = useEnvioPerfil((atualizado) => {
    setMe(atualizado)
    setSenhaAtual('')
    setNovaSenha('')
    setConfirmacao('')
  })

  async function salvar(event: FormEvent) {
    event.preventDefault()
    envio.setErro(null)
    envio.setSucesso(null)
    if (!me) return
    if (!senhaAtual) return envio.setErro('Informe a senha atual para confirmar a alteração.')
    if (!isSenhaForte(novaSenha)) {
      return envio.setErro('Use uma senha forte: 8 a 72 caracteres, com maiúscula, minúscula, dígito e caractere especial.')
    }
    if (novaSenha !== confirmacao) return envio.setErro('As senhas não conferem.')
    await envio.enviar({ senhaAtual, nome: me.nome, email: me.email, novaSenha })
  }

  return (
    <PerfilSubpagina
      titulo="Segurança"
      descricao="Troque a senha e gerencie suas sessões ativas."
      carregando={carregando}
      erro={erroCarga}
    >
      <section className="card perfil-card perfil-card--estreito" aria-labelledby="perfil-seguranca-titulo">
        <h2 id="perfil-seguranca-titulo" className="perfil-card__titulo">
          Alterar senha
        </h2>
        <p className="perfil-card__descricao">A senha atual é obrigatória para confirmar a alteração.</p>
        <form className="auth-form" onSubmit={salvar} noValidate>
          <CampoSenha id="senhaAtual" label="Senha atual" value={senhaAtual} onChange={setSenhaAtual} autoComplete="current-password" required />
          <CampoSenha id="novaSenha" label="Nova senha" value={novaSenha} onChange={setNovaSenha} autoComplete="new-password" mostrarChecklist={novaSenha.length > 0} />
          <CampoSenha id="confirmacao" label="Confirmar nova senha" value={confirmacao} onChange={setConfirmacao} autoComplete="new-password" />
          {envio.erro ? <InlineAlert>{envio.erro}</InlineAlert> : null}
          {envio.sucesso ? (
            <p className="auth-success" role="status">
              {envio.sucesso} As outras sessões foram encerradas; neste aparelho você continua conectado por até 15 minutos e depois
              precisará entrar de novo.
            </p>
          ) : null}
          <button type="submit" className="btn btn--primary" disabled={envio.enviando} aria-busy={envio.enviando}>
            {envio.enviando ? 'Salvando…' : 'Salvar'}
          </button>
        </form>
      </section>
      <SessoesAtivas recarregarQuando={envio.sucesso} />
    </PerfilSubpagina>
  )
}
