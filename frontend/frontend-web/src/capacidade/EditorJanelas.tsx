import { PlusIcon, XIcon } from '@phosphor-icons/react'
import { useEffect, useState } from 'react'

import { InlineAlert } from '../feedback/InlineAlert'
import { useToast } from '../feedback/ToastProvider'
import { listarJanelas, salvarJanelas, type JanelaHorario } from './api/janelaHorarioApi'
import type { DiaSemana } from './api/capacidadeSemanalApi'
import { DIAS, mensagemErro } from './rascunhoSemana'

const MAXIMO_POR_DIA = 6
const NOMES_EXTENSOS: Record<DiaSemana, string> = {
  SEGUNDA: 'Segunda-feira',
  TERCA: 'Terça-feira',
  QUARTA: 'Quarta-feira',
  QUINTA: 'Quinta-feira',
  SEXTA: 'Sexta-feira',
  SABADO: 'No sábado',
  DOMINGO: 'No domingo',
}

function minutos(hora: string): number {
  const [h, m] = hora.split(':').map(Number)
  return h * 60 + m
}

/** As mesmas regras da API, para não perder o digitado num 400. */
function validar(janelas: JanelaHorario[]): string | null {
  if (janelas.some((j) => !j.inicio || !j.fim)) {
    return 'Preencha o início e o fim de cada janela.'
  }
  if (janelas.some((j) => minutos(j.fim) - minutos(j.inicio) < 30)) {
    return 'O fim precisa ser pelo menos 30 minutos depois do início.'
  }
  const sobrepoe = janelas.some((a, i) =>
    janelas.some(
      (b, k) => i !== k && a.diaSemana === b.diaSemana && a.inicio <= b.inicio && b.inicio < a.fim,
    ),
  )
  return sobrepoe ? 'Há janelas sobrepostas no mesmo dia.' : null
}

export function EditorJanelas() {
  const toast = useToast()
  /** `null` até a leitura dar certo: salvar antes disso apagaria o que está gravado. */
  const [janelas, setJanelas] = useState<JanelaHorario[] | null>(null)
  const [erro, setErro] = useState<string | null>(null)
  const [salvando, setSalvando] = useState(false)

  useEffect(() => {
    let ativo = true
    listarJanelas()
      .then((lista) => {
        if (ativo) {
          setJanelas(lista)
        }
      })
      .catch((error) => {
        if (ativo) {
          setErro(mensagemErro(error, 'Não foi possível carregar as janelas de horário.'))
        }
      })
    return () => {
      ativo = false
    }
  }, [])

  function alterar(alvo: JanelaHorario, campo: 'inicio' | 'fim', valor: string) {
    setJanelas((atual) => atual?.map((j) => (j === alvo ? { ...j, [campo]: valor } : j)) ?? null)
  }

  async function salvar() {
    if (!janelas) {
      return
    }
    const invalida = validar(janelas)
    setErro(invalida)
    if (invalida) {
      return
    }
    setSalvando(true)
    try {
      setJanelas(await salvarJanelas(janelas))
      toast.success('Janelas salvas')
    } catch (error) {
      setErro(mensagemErro(error, 'Não foi possível salvar as janelas de horário.'))
    } finally {
      setSalvando(false)
    }
  }

  return (
    <section className="capacidade-janelas card" aria-labelledby="janelas-titulo">
      <h2 id="janelas-titulo">Janelas de horário</h2>
      <p className="capacidade-hint">
        Diga quando você está disponível para o plano marcar o horário dos blocos. Sem janelas, o
        plano não tem horários.
      </p>
      {erro ? <InlineAlert>{erro}</InlineAlert> : null}
      <ul className="capacidade-janelas__dias">
        {DIAS.map(({ valor, label }) => {
          const doDia = janelas?.filter((j) => j.diaSemana === valor) ?? []
          const dia = label.toLowerCase()
          // Nome por extenso: a grade de horas da mesma página já mostra "Segunda".
          const nome = NOMES_EXTENSOS[valor]
          return (
            <li key={valor} className="capacidade-janelas__dia">
              <span className="capacidade-janelas__nome">{nome}</span>
              {doDia.map((janela, i) => (
                <span key={i} className="capacidade-janelas__faixa">
                  <input
                    type="time"
                    aria-label={`Início da janela ${i + 1} de ${dia}`}
                    value={janela.inicio}
                    disabled={salvando}
                    onChange={(event) => alterar(janela, 'inicio', event.target.value)}
                  />
                  <span aria-hidden>–</span>
                  <input
                    type="time"
                    aria-label={`Fim da janela ${i + 1} de ${dia}`}
                    value={janela.fim}
                    disabled={salvando}
                    onChange={(event) => alterar(janela, 'fim', event.target.value)}
                  />
                  <button
                    type="button"
                    className="btn btn--ghost btn--icon btn--touch"
                    aria-label={`Remover janela ${i + 1} de ${dia}`}
                    disabled={salvando}
                    onClick={() => setJanelas((atual) => atual?.filter((j) => j !== janela) ?? null)}
                  >
                    <XIcon aria-hidden />
                  </button>
                </span>
              ))}
              <button
                type="button"
                className="btn btn--ghost btn--sm"
                aria-label={`Adicionar janela em ${dia}`}
                disabled={!janelas || salvando || doDia.length >= MAXIMO_POR_DIA}
                onClick={() =>
                  setJanelas((atual) => [...(atual ?? []), { diaSemana: valor, inicio: '', fim: '' }])
                }
              >
                <PlusIcon aria-hidden />
                Janela
              </button>
            </li>
          )
        })}
      </ul>
      <button
        type="button"
        className="btn btn--primary"
        onClick={() => void salvar()}
        disabled={!janelas || salvando}
        aria-busy={salvando}
      >
        {salvando ? 'Salvando…' : 'Salvar janelas'}
      </button>
    </section>
  )
}
