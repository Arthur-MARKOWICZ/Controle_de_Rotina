import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react'
import { useNavigate } from 'react-router-dom'

import { useSessaoAtiva } from '../execucao/SessaoAtivaContext'
import { useToast } from '../feedback/ToastProvider'
import { iniciarHabitoAvulso, type HabitoResponse } from '../habito/api/habitoApi'
import { podeSessaoHabito } from '../habito/HabitoCard'
import { dataHojeIso } from '../planner/data'
import { iniciarTarefaSessao, type TarefaResponse } from '../tarefa/api/tarefaApi'
import { SessaoDuracaoDialog } from '../tarefa/SessaoDuracaoDialog'
import { blocoAbertoNoAprovado, podeSessaoTarefa } from '../tarefa/sessaoTarefa'
import { carregarItensPaleta, normalizar, type ItensPaleta } from './buscaPaleta'
import { rotuloPorRota } from './documentTitle'
import { useQuickAdd } from './QuickAddContext'

const TELAS = [
  '/tarefas',
  '/decidir',
  '/projetos',
  '/objetivos',
  '/plano',
  '/habitos',
  '/capacidade',
  '/calendario',
  '/historico',
  '/tags',
  '/sugestoes',
  '/revisao',
  '/perfil',
  '/perfil/integracoes/github',
  '/perfil/integracoes/google',
  '/perfil/integracoes/slack',
  '/perfil/integracoes/notion',
  '/perfil/integracoes/mcp',
  '/ajuda',
]

type Props = {
  open: boolean
  onClose: () => void
}

type Opcao = { chave: string; rotulo: string; executar: () => void }
type Grupo = { nome: string; opcoes: Opcao[] }

type ListaProps = {
  onClose: () => void
  onIniciarTarefa: (tarefa: TarefaResponse) => void
  onIniciarHabito: (habito: HabitoResponse) => void
}

/** Montada a cada abertura: a busca começa vazia e os dados são recarregados. */
function Paleta({ onClose, onIniciarTarefa, onIniciarHabito }: ListaProps) {
  const navigate = useNavigate()
  const { novaTarefa } = useQuickAdd()
  const listaId = useId()
  const dialogRef = useRef<HTMLDialogElement>(null)
  const inputRef = useRef<HTMLInputElement>(null)
  const [gatilho] = useState(() => document.activeElement)
  const acionou = useRef(false)
  const [itens, setItens] = useState<ItensPaleta | null>(null)
  const [texto, setTexto] = useState('')
  const [modoTimer, setModoTimer] = useState(false)
  /** `null`: a primeira opção. Por chave, para os dados que chegam não trocarem o alvo do Enter. */
  const [chaveAtiva, setChaveAtiva] = useState<string | null>(null)
  const chaveVisivel = useRef<string | null>(null)

  function restaurarFoco() {
    if (gatilho instanceof HTMLElement && gatilho.isConnected) {
      gatilho.focus()
    }
  }

  useEffect(() => {
    const dialog = dialogRef.current
    if (dialog && !dialog.open) {
      dialog.showModal()
    }
    inputRef.current?.focus()
    return () => {
      // Depois de uma ação, o foco já foi devolvido e pode estar no que ela abriu.
      if (!acionou.current) {
        restaurarFoco()
      }
    }
  }, [])

  useEffect(() => {
    let montado = true
    void carregarItensPaleta().then((carregados) => {
      if (montado) {
        setChaveAtiva(chaveVisivel.current)
        setItens(carregados)
      }
    })
    return () => {
      montado = false
    }
  }, [])

  /** Fecha antes de agir: com o modal aberto a ação não conseguiria mover o foco. */
  function fecharE(acao: () => void) {
    return () => {
      acionou.current = true
      dialogRef.current?.close()
      restaurarFoco()
      onClose()
      acao()
    }
  }

  function trocarModo(timer: boolean) {
    setModoTimer(timer)
    setTexto('')
    setChaveAtiva(null)
  }

  const irPara = (rota: string) => fecharE(() => navigate(rota))

  const acoes: Opcao[] = [
    { chave: 'nova-tarefa', rotulo: 'Nova tarefa', executar: fecharE(novaTarefa) },
    { chave: 'novo-projeto', rotulo: 'Novo projeto', executar: irPara('/projetos/nova') },
    { chave: 'novo-habito', rotulo: 'Novo hábito', executar: irPara('/habitos/nova') },
    {
      chave: 'gerar-plano',
      rotulo: 'Gerar plano de hoje',
      executar: fecharE(() => navigate('/plano', { state: { gerar: true } })),
    },
    { chave: 'iniciar-timer', rotulo: 'Iniciar timer', executar: () => trocarModo(true) },
    ...TELAS.map((rota) => ({
      chave: rota,
      rotulo: `Ir para ${rotuloPorRota(rota)}`,
      executar: irPara(rota),
    })),
  ]

  const tarefas = itens?.tarefas ?? []
  const projetos = itens?.projetos ?? []
  const habitos = itens?.habitos ?? []
  const busca = normalizar(texto.trim())

  const candidatos: Grupo[] = modoTimer
    ? [
        {
          nome: 'Tarefas',
          opcoes: tarefas.filter(podeSessaoTarefa).map((t) => ({
            chave: t.id,
            rotulo: t.titulo,
            executar: fecharE(() => onIniciarTarefa(t)),
          })),
        },
        {
          nome: 'Hábitos',
          opcoes: habitos
            .filter(
              (h) =>
                h.tipo !== 'METRICA' &&
                podeSessaoHabito(h) &&
                itens?.feitosHoje?.has(h.id) === false,
            )
            .map((h) => ({
              chave: h.id,
              rotulo: h.titulo,
              executar: fecharE(() => onIniciarHabito(h)),
            })),
        },
      ]
    : [
        // Sem texto, só as ações.
        ...(busca
          ? [
              {
                nome: 'Tarefas',
                opcoes: tarefas.map((t) => ({
                  chave: t.id,
                  rotulo: t.titulo,
                  executar: irPara(`/tarefas/${t.id}`),
                })),
              },
              {
                nome: 'Projetos',
                opcoes: projetos.map((p) => ({
                  chave: p.id,
                  rotulo: p.nome,
                  executar: irPara(`/projetos/${p.id}`),
                })),
              },
              {
                nome: 'Hábitos',
                opcoes: habitos.map((h) => ({
                  chave: h.id,
                  rotulo: h.titulo,
                  executar: irPara(`/habitos/${h.id}`),
                })),
              },
            ]
          : []),
        { nome: 'Ações', opcoes: acoes },
      ]

  const grupos = candidatos
    .map((g) => ({ ...g, opcoes: g.opcoes.filter((o) => normalizar(o.rotulo).includes(busca)) }))
    .filter((g) => g.opcoes.length > 0)
  const opcoes = grupos.flatMap((g) => g.opcoes)
  const indice = opcoes.length
    ? Math.max(0, opcoes.findIndex((o) => o.chave === chaveAtiva))
    : -1
  const idDaOpcao = (opcao: Opcao) => `${listaId}-${opcao.chave}`
  const idAtivo = indice >= 0 ? idDaOpcao(opcoes[indice]) : undefined

  useEffect(() => {
    chaveVisivel.current = opcoes[indice]?.chave ?? null
  })

  useEffect(() => {
    if (idAtivo) {
      document.getElementById(idAtivo)?.scrollIntoView?.({ block: 'nearest' })
    }
  }, [idAtivo])

  function handleKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.nativeEvent.isComposing) {
      return
    }
    if ((event.key === 'ArrowDown' || event.key === 'ArrowUp') && opcoes.length > 0) {
      event.preventDefault()
      const passo = event.key === 'ArrowDown' ? 1 : -1
      setChaveAtiva(opcoes[(indice + passo + opcoes.length) % opcoes.length].chave)
    } else if (event.key === 'Enter') {
      event.preventDefault()
      opcoes[indice]?.executar()
    } else if (event.key === 'Backspace' && modoTimer && !texto) {
      event.preventDefault()
      trocarModo(false)
    }
  }

  const rotuloBusca = modoTimer
    ? 'Iniciar timer: buscar tarefa ou hábito'
    : 'Buscar tarefas, projetos, hábitos e ações'
  const contagem =
    opcoes.length > 0
      ? `${opcoes.length} resultado${opcoes.length === 1 ? '' : 's'}`
      : itens
        ? 'Nenhum resultado'
        : null

  return (
    <dialog
      ref={dialogRef}
      className="paleta"
      aria-label="Paleta de comandos"
      onCancel={(event) => {
        event.preventDefault()
        onClose()
      }}
      onKeyDown={(event) => {
        if (event.key === 'Escape') {
          event.preventDefault()
          onClose()
        }
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) {
          onClose()
        }
      }}
    >
      <div className="paleta__corpo">
        <div className="paleta__topo">
          <input
            ref={inputRef}
            type="text"
            role="combobox"
            className="combobox__campo"
            aria-label={rotuloBusca}
            aria-expanded="true"
            aria-controls={listaId}
            aria-autocomplete="list"
            aria-activedescendant={idAtivo}
            autoComplete="off"
            placeholder={rotuloBusca}
            value={texto}
            onChange={(event) => {
              setTexto(event.target.value)
              setChaveAtiva(null)
            }}
            onKeyDown={handleKeyDown}
          />
          <button type="button" className="btn btn--ghost btn--sm" onClick={onClose}>
            Fechar
          </button>
        </div>
        <p className="paleta__status" role="status">
          {itens ? null : <span>Carregando…</span>}
          {contagem ? <span>{contagem}</span> : null}
          {itens?.incompleto ? (
            <span>Busca incompleta: parte dos itens não pôde ser carregada.</span>
          ) : null}
        </p>
        <div id={listaId} role="listbox" aria-label="Resultados" className="paleta__lista">
          {grupos.map((grupo) => (
            <div key={grupo.nome} role="group" aria-label={grupo.nome}>
              <div className="paleta__grupo-titulo" aria-hidden="true">
                {grupo.nome}
              </div>
              {grupo.opcoes.map((opcao) => {
                const id = idDaOpcao(opcao)
                return (
                  <div
                    key={opcao.chave}
                    id={id}
                    role="option"
                    aria-selected={id === idAtivo}
                    className={
                      id === idAtivo
                        ? 'combobox__opcao combobox__opcao--ativa'
                        : 'combobox__opcao'
                    }
                    // O foco não sai do campo de busca.
                    onMouseDown={(event) => event.preventDefault()}
                    onClick={opcao.executar}
                  >
                    {opcao.rotulo}
                  </div>
                )
              })}
            </div>
          ))}
        </div>
      </div>
    </dialog>
  )
}

export function PaletaComandos({ open, onClose }: Props) {
  const toast = useToast()
  const { registrarInicio, refrescarDoDia } = useSessaoAtiva()
  const [escolhendo, setEscolhendo] = useState<TarefaResponse | null>(null)
  const [ocupado, setOcupado] = useState(false)
  const emAndamento = useRef(false)
  const restante = escolhendo?.restanteMinutos ?? escolhendo?.duracaoMinutos ?? 0

  function avisarErro(error: unknown, padrao: string) {
    toast.error(error instanceof Error ? error.message : padrao)
  }

  async function aposIniciar() {
    toast.success('Sessão iniciada')
    await refrescarDoDia()
    // A tela por baixo (plano do dia) se recarrega.
    window.dispatchEvent(new CustomEvent('sessao-ativa:atualizada', { detail: {} }))
  }

  /** Um início por vez: a paleta pode ser reaberta antes de a API responder. */
  async function umPorVez(iniciar: () => Promise<void>) {
    if (emAndamento.current) {
      toast.info('Já há um timer sendo iniciado.')
      return
    }
    emAndamento.current = true
    try {
      await iniciar()
    } finally {
      emAndamento.current = false
    }
  }

  async function iniciarTarefa(tarefa: TarefaResponse, duracaoMinutos?: number, blocoId?: string) {
    setOcupado(true)
    try {
      const execucao = await iniciarTarefaSessao(tarefa.id, {
        data: dataHojeIso(),
        duracaoMinutos,
        blocoId,
      })
      registrarInicio(
        tarefa.titulo,
        duracaoMinutos ?? tarefa.restanteMinutos ?? tarefa.duracaoMinutos,
        execucao,
      )
      setEscolhendo(null)
      await aposIniciar()
    } catch (error) {
      avisarErro(error, 'Não foi possível iniciar a sessão.')
    } finally {
      setOcupado(false)
    }
  }

  async function escolherTarefa(tarefa: TarefaResponse) {
    try {
      const blocoId = await blocoAbertoNoAprovado(tarefa.id)
      if (blocoId) {
        await iniciarTarefa(tarefa, undefined, blocoId)
      } else if (document.querySelector('dialog[open]')) {
        // A consulta demorou e há outro modal (a paleta reaberta): não empilha o de duração.
        toast.info(`Escolha "${tarefa.titulo}" de novo para iniciar o timer.`)
      } else {
        setEscolhendo(tarefa)
      }
    } catch (error) {
      avisarErro(error, 'Não foi possível verificar o plano de hoje.')
    }
  }

  async function iniciarHabito(habito: HabitoResponse) {
    try {
      const execucao = await iniciarHabitoAvulso(habito.id, dataHojeIso())
      registrarInicio(habito.titulo, habito.duracaoMinutos ?? 0, execucao, { habitoId: habito.id })
      await aposIniciar()
    } catch (error) {
      avisarErro(error, 'Não foi possível iniciar o hábito.')
    }
  }

  return (
    <>
      {open ? (
        <Paleta
          onClose={onClose}
          onIniciarTarefa={(tarefa) => void umPorVez(() => escolherTarefa(tarefa))}
          onIniciarHabito={(habito) => void umPorVez(() => iniciarHabito(habito))}
        />
      ) : null}
      <SessaoDuracaoDialog
        open={escolhendo != null}
        restanteMinutos={restante}
        tituloAcao="Iniciar sessão"
        ocupado={ocupado}
        onClose={() => setEscolhendo(null)}
        onConfirm={(duracao) => {
          if (escolhendo) {
            void umPorVez(() => iniciarTarefa(escolhendo, duracao))
          }
        }}
      />
    </>
  )
}
