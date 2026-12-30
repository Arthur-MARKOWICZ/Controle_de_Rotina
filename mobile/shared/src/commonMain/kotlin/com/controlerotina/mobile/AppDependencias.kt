package com.controlerotina.mobile

import com.controlerotina.mobile.api.ApiHttp
import com.controlerotina.mobile.api.KtorRotinaApi
import com.controlerotina.mobile.api.RotinaApi
import com.controlerotina.mobile.arquivo.SalvadorArquivo
import com.controlerotina.mobile.arquivo.SemSalvadorArquivo
import com.controlerotina.mobile.atualizacao.VerificadorAtualizacao
import com.controlerotina.mobile.dominio.hojeIso
import com.controlerotina.mobile.estado.DecidirDetalheViewModel
import com.controlerotina.mobile.estado.DecidirViewModel
import com.controlerotina.mobile.estado.EditarTarefaViewModel
import com.controlerotina.mobile.estado.EstadoApp
import com.controlerotina.mobile.estado.HabitoFormViewModel
import com.controlerotina.mobile.estado.HabitosViewModel
import com.controlerotina.mobile.estado.HojeViewModel
import com.controlerotina.mobile.estado.Navegacao
import com.controlerotina.mobile.estado.OpcoesProjeto
import com.controlerotina.mobile.estado.PerfilViewModel
import com.controlerotina.mobile.estado.ProjetoDetalheViewModel
import com.controlerotina.mobile.estado.ProjetosViewModel
import com.controlerotina.mobile.estado.SessaoAtivaStore
import com.controlerotina.mobile.estado.SessoesContaViewModel
import com.controlerotina.mobile.estado.SessaoViewModel
import com.controlerotina.mobile.estado.SugestoesGithubViewModel
import com.controlerotina.mobile.estado.TarefasViewModel
import com.controlerotina.mobile.lembrete.AgendaHabitos
import com.controlerotina.mobile.lembrete.AgendadorHabitos
import com.controlerotina.mobile.lembrete.AgendadorHabitosFaltam
import com.controlerotina.mobile.lembrete.AgendadorLembretes
import com.controlerotina.mobile.lembrete.AgendarHabitos
import com.controlerotina.mobile.lembrete.ExecutorAvisoHabito
import com.controlerotina.mobile.lembrete.ExecutorHabitosFaltam
import com.controlerotina.mobile.lembrete.ExecutorLembrete
import com.controlerotina.mobile.lembrete.LembretesViewModel
import com.controlerotina.mobile.lembrete.Notificador
import com.controlerotina.mobile.lembrete.PermissaoNotificacao
import com.controlerotina.mobile.lembrete.PreferenciasHabitosFaltam
import com.controlerotina.mobile.lembrete.PreferenciasLembretes
import com.controlerotina.mobile.lembrete.SemNotificacao
import com.controlerotina.mobile.sessao.PreferenciasLocais
import com.controlerotina.mobile.sessao.SecureTokenStore
import com.controlerotina.mobile.ui.urlAjuda
import com.controlerotina.mobile.ui.urlEsqueciSenha
import io.ktor.client.engine.HttpClientEngine
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/**
 * DI manual (design D5): um grafo criado no Application e vivo enquanto o processo vive,
 * então os view-models sobrevivem a rotação de tela sem biblioteca de lifecycle.
 */
class AppDependencias(
    engine: HttpClientEngine,
    private val baseUrl: String,
    tokenStore: SecureTokenStore,
    preferencias: PreferenciasLocais,
    private val notificador: Notificador = SemNotificacao,
    private val agendador: AgendadorLembretes = SemNotificacao,
    permissao: PermissaoNotificacao = SemNotificacao,
    private val agendadorHabitos: AgendadorHabitosFaltam = SemNotificacao,
    /** Alarmes dos avisos por hábito. */
    agendadorAvisos: AgendadorHabitos = SemNotificacao,
    /** Seletor de arquivo da plataforma, para o export LGPD. */
    salvadorArquivo: SalvadorArquivo = SemSalvadorArquivo,
    /** Relógio e fuso dos lembretes; os testes passam valores fixos. */
    clock: Clock = Clock.System,
    fuso: () -> TimeZone = { TimeZone.currentSystemDefault() },
    val escopo: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    /** Origem do site (WEB_BASE_URL), quando diferente da API. Alimenta "Esqueci a senha" e a ajuda. */
    val webBaseUrl: String = "",
    /** `versionName` instalado; vazio desliga o aviso de atualização (debug e testes). */
    versaoInstalada: String = "",
    /** Versão enviada em `X-Cliente`; em debug precisa ser não vazia. */
    versaoCliente: String = versaoInstalada.ifBlank { "debug" },
) {
    private val http = ApiHttp(engine, baseUrl, tokenStore, cliente = "android/${versaoCliente.ifBlank { "debug" }}")
    val urlEsqueciSenha: String = urlEsqueciSenha(baseUrl, webBaseUrl)
    val urlAjuda: String = urlAjuda(baseUrl, webBaseUrl)
    fun urlAjudaSecao(secao: String): String = urlAjuda(baseUrl, webBaseUrl, secao)
    val api: RotinaApi = KtorRotinaApi(http)
    private val hoje: () -> String = { hojeIso() }

    val verificadorAtualizacao = VerificadorAtualizacao(engine, preferencias, clock, versaoInstalada)
    private var atualizacaoVerificada = false

    fun dispensarAtualizacao() {
        escopo.launch { verificadorAtualizacao.dispensar() }
    }

    /** Dispara a checagem de nova versão uma vez por processo; falhas são silenciosas. */
    fun verificarAtualizacaoUmaVez() {
        if (atualizacaoVerificada) return
        atualizacaoVerificada = true
        escopo.launch { verificadorAtualizacao.verificar() }
    }

    val sessaoAtiva = SessaoAtivaStore(api, preferencias, hoje)
    val hojeVm = HojeViewModel(api, sessaoAtiva, hoje, escopo)
    val tarefasVm = TarefasViewModel(api, sessaoAtiva, hoje, escopo)
    private val agendaHabitos = AgendaHabitos(preferencias)

    /** Avisos por hábito: usado pela UI, pelo worker diário, pelo boot e pelo receiver de alarme. */
    val agendarHabitos = AgendarHabitos(api, agendaHabitos, agendadorAvisos, clock, fuso)
    val executorAvisoHabito = ExecutorAvisoHabito(api, agendaHabitos, notificador, clock)

    val habitosVm = HabitosViewModel(
        api,
        sessaoAtiva,
        hoje,
        escopo,
        aoCarregar = { lista -> agendarHabitos.executar(hojeConhecido = lista) },
        aoConcluir = { habito -> agendarHabitos.reconciliar(listOf(habito.copy(cumprido = true))) },
    )

    val navegacao = Navegacao()
    val opcoesProjeto = OpcoesProjeto(api)
    val projetosVm = ProjetosViewModel(api, sessaoAtiva, escopo, aoMudarProjetos = { opcoesProjeto.carregar() })
    val projetoDetalheVm = ProjetoDetalheViewModel(api, sessaoAtiva, escopo) { projeto ->
        projetosVm.aplicar(projeto)
        opcoesProjeto.carregar()
    }
    val editarTarefaVm = EditarTarefaViewModel(
        api,
        sessaoAtiva,
        escopo,
        aoSalvar = { tarefa ->
            tarefasVm.substituir(tarefa)
            projetoDetalheVm.aplicarTarefa(tarefa)
        },
        aoMudarFilhos = { paiId -> tarefasVm.atualizarPai(paiId) },
    )
    val decidirVm = DecidirViewModel(api, sessaoAtiva, escopo)
    val decidirDetalheVm = DecidirDetalheViewModel(
        api,
        sessaoAtiva,
        escopo,
        aoMudar = { item, removido -> decidirVm.aplicar(item, removido) },
        aoPromover = { tarefasVm.recarregar() },
    )

    private val preferenciasLembretes = PreferenciasLembretes(preferencias)
    private val preferenciasHabitos = PreferenciasHabitosFaltam(preferencias)
    val lembretesVm = LembretesViewModel(
        preferenciasLembretes, agendador, permissao, api, preferenciasHabitos, agendadorHabitos, clock, fuso, agendaHabitos,
    )
    val sugestoesGithubVm = SugestoesGithubViewModel(api, sessaoAtiva, escopo)
    val sessoesContaVm = SessoesContaViewModel(api, sessaoAtiva, escopo)

    // H-06: salvar ou excluir hábito reagenda os lembretes já ligados (design D8).
    val habitoFormVm = HabitoFormViewModel(api, sessaoAtiva, aoMudar = { lembretesVm.reagendarLigados() })

    /** Usado pelo worker de lembrete no mesmo processo: mesmo `ApiHttp`, mesmo Mutex de refresh (design L2). */
    val executorLembrete = ExecutorLembrete(api, preferenciasLembretes, notificador, agendador, clock, fuso)

    val executorHabitosFaltam = ExecutorHabitosFaltam(api, preferenciasHabitos, notificador, agendadorHabitos, clock, fuso)

    // Logout ou sessão expirada: nada do usuário anterior pode aparecer para o próximo login.
    val sessao = SessaoViewModel(
        http,
        escopo,
        aoAutenticar = {
            lembretesVm.reagendarLigados()
            agendarHabitos.agendarProximoDiario()
            agendarHabitos.executar()
        },
        aoEncerrar = ::encerrarSessaoLocal,
    )

    val perfilVm = PerfilViewModel(
        api,
        salvadorArquivo,
        hoje,
        escopo,
        aoExcluirConta = { sessao.encerrarPorContaExcluida() },
    )

    private suspend fun encerrarSessaoLocal() {
        agendador.cancelarTodos()
        agendadorHabitos.cancelarTodos()
        agendarHabitos.encerrar()
        notificador.limparTodas()
        sessaoAtiva.limpar()
        hojeVm.limpar()
        tarefasVm.limpar()
        habitosVm.limpar()
        habitoFormVm.limpar()
        projetosVm.limpar()
        decidirVm.limpar()
        sugestoesGithubVm.limpar()
        sessoesContaVm.limpar()
        opcoesProjeto.limpar()
        perfilVm.limpar()
        navegacao.limpar()
    }

    private val _retornos = MutableStateFlow(0)

    /** Incrementa quando o app volta ao primeiro plano; as telas recarregam. */
    val retornosAoPrimeiroPlano: StateFlow<Int> = _retornos.asStateFlow()

    fun aoVoltarAoPrimeiroPlano() {
        _retornos.value += 1
        // Troca de fuso ou de dia com o app em outra aba: recalcula os avisos (só com sessão).
        if (sessao.estado.value == EstadoApp.Autenticado) escopo.launch { agendarHabitos.executar() }
    }
}
