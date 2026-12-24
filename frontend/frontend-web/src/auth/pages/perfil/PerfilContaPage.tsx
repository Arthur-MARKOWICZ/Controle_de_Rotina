import { useState, type FormEvent } from 'react'

import { ControleAvisoBloco } from '../../../aviso/ControleAvisoBloco'
import { InlineAlert } from '../../../feedback/InlineAlert'
import { atualizarResumoEmail } from '../../api/meApi'
import { CampoSenha } from '../../components/CampoSenha'
import { isEmailValido } from '../../validation/email'
import { PerfilSubpagina } from './PerfilSubpagina'
import { useEnvioPerfil, useMe } from './usePerfil'

/** /perfil/conta: nome e email. */
export function PerfilContaPage() {
  const { me, setMe, carregando, erro: erroCarga } = useMe()
  const [nome, setNome] = useState<string | null>(null)
  const [email, setEmail] = useState<string | null>(null)
  const [senhaAtual, setSenhaAtual] = useState('')
  const envio = useEnvioPerfil((atualizado) => {
    setMe(atualizado)
    setNome(atualizado.nome)
    setEmail(atualizado.email)
    setSenhaAtual('')
    // Salvar a conta pode desligar o resumo: o aviso anterior ficaria mentindo.
    setAvisoResumo(null)
  })

  const [salvandoResumo, setSalvandoResumo] = useState(false)
  const [avisoResumo, setAvisoResumo] = useState<{ erro: boolean; texto: string } | null>(null)

  async function alternarResumo(ativo: boolean) {
    setAvisoResumo(null)
    setSalvandoResumo(true)
    try {
      setMe(await atualizarResumoEmail(ativo))
      setAvisoResumo({ erro: false, texto: ativo ? 'Resumo diário ligado.' : 'Resumo diário desligado.' })
    } catch {
      setAvisoResumo({ erro: true, texto: 'Não foi possível salvar. Tente novamente.' })
    } finally {
      setSalvandoResumo(false)
    }
  }

  const nomeAtual = nome ?? me?.nome ?? ''
  const emailAtual = email ?? me?.email ?? ''

  async function salvar(event: FormEvent) {
    event.preventDefault()
    envio.setErro(null)
    envio.setSucesso(null)
    if (!senhaAtual) return envio.setErro('Informe a senha atual para confirmar a alteração.')
    if (!nomeAtual.trim()) return envio.setErro('Informe o nome.')
    if (!isEmailValido(emailAtual)) return envio.setErro('Informe um email válido.')
    await envio.enviar({ senhaAtual, nome: nomeAtual.trim(), email: emailAtual.trim() })
  }

  return (
    <PerfilSubpagina titulo="Conta" descricao="Nome e email da sua conta." carregando={carregando} erro={erroCarga}>
      <section className="card perfil-card perfil-card--estreito" aria-labelledby="perfil-conta-titulo">
        <h2 id="perfil-conta-titulo" className="perfil-card__titulo">
          Dados
        </h2>
        <p className="perfil-card__descricao">A senha atual é obrigatória para confirmar qualquer alteração.</p>
        <form className="auth-form" onSubmit={salvar} noValidate>
          <div className="field">
            <label htmlFor="nome">Nome</label>
            <input id="nome" name="nome" type="text" autoComplete="name" value={nomeAtual} onChange={(e) => setNome(e.target.value)} required />
          </div>
          <div className="field">
            <label htmlFor="email">Email</label>
            <input id="email" name="email" type="email" autoComplete="email" value={emailAtual} onChange={(e) => setEmail(e.target.value)} required />
          </div>
          <CampoSenha id="senhaAtual" label="Senha atual" value={senhaAtual} onChange={setSenhaAtual} autoComplete="current-password" required />
          {envio.erro ? <InlineAlert>{envio.erro}</InlineAlert> : null}
          {envio.sucesso ? <p className="auth-success" role="status">{envio.sucesso}</p> : null}
          <button type="submit" className="btn btn--primary" disabled={envio.enviando} aria-busy={envio.enviando}>
            {envio.enviando ? 'Salvando…' : 'Salvar'}
          </button>
        </form>
      </section>
      <section className="card perfil-card perfil-card--estreito" aria-labelledby="perfil-resumo-titulo">
        <h2 id="perfil-resumo-titulo" className="perfil-card__titulo">
          E-mail
        </h2>
        <p id="perfil-resumo-dica" className="perfil-card__descricao">
          Plano do dia e tarefas atrasadas, enviados às 07:00 (horário de Brasília) para {me?.email}.
        </p>
        <label className="perfil-resumo__opcao">
          <input
            type="checkbox"
            role="switch"
            aria-describedby="perfil-resumo-dica"
            checked={me?.resumoEmail ?? false}
            disabled={salvandoResumo}
            onChange={(e) => void alternarResumo(e.target.checked)}
          />
          <span>Resumo diário por e-mail</span>
        </label>
        {avisoResumo?.erro ? <InlineAlert>{avisoResumo.texto}</InlineAlert> : null}
        {avisoResumo && !avisoResumo.erro ? <p className="auth-success" role="status">{avisoResumo.texto}</p> : null}
      </section>
      <ControleAvisoBloco />
    </PerfilSubpagina>
  )
}
