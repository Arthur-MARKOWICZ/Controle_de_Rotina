package com.controlerotina.mobile.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.controlerotina.mobile.AppDependencias
import com.controlerotina.mobile.api.SessaoConta
import com.controlerotina.mobile.estado.EstadoIntroFoco
import com.controlerotina.mobile.estado.EstadoSessoesConta
import com.controlerotina.mobile.estado.deveFocarIntroducao
import com.controlerotina.mobile.estado.focoDepoisDeEncerrarSessao
import com.controlerotina.mobile.estado.introMudouFoco
import com.controlerotina.mobile.estado.pedirFocoIntroducao
import com.controlerotina.mobile.estado.idsOutrasSessoes
import com.controlerotina.mobile.estado.mensagemEncerrarTodasSessoes
import com.controlerotina.mobile.estado.nomeDispositivoSessao
import com.controlerotina.mobile.estado.textoEntrouEmSessao
import com.controlerotina.mobile.estado.textoUltimaRenovacaoSessao
import kotlinx.coroutines.launch

@Composable
fun SessoesAtivasTela(deps: AppDependencias, modifier: Modifier) {
    val vm = deps.sessoesContaVm
    val estado by vm.estado.collectAsState()
    var alvo by remember { mutableStateOf<SessaoConta?>(null) }
    var todas by remember { mutableStateOf(false) }
    var focoPendente by remember { mutableStateOf<String?>(null) }
    var introFoco by remember { mutableStateOf(EstadoIntroFoco()) }
    val focoIntroducao = remember { FocusRequester() }
    val focosEncerrar = remember { mutableMapOf<String, FocusRequester>() }
    val lancar: (suspend () -> Unit) -> Unit = { vm.escopo.launch { it() } }
    val outras = estado.itens.filter { !it.atual }
    val idsOutras = idsOutrasSessoes(estado.itens)
    val ocupado = estado.encerrandoId != null || estado.encerrandoTodas

    LaunchedEffect(Unit) { vm.carregar() }
    AplicarFocoSessao(
        estado, focoPendente, introFoco.focavel, focoIntroducao, focosEncerrar,
        { introFoco = pedirFocoIntroducao(introFoco) },
    ) { focoPendente = null }
    TelaDetalhe(
        "Sessões ativas",
        onVoltar = { deps.navegacao.voltar() },
        modifier = modifier,
    ) {
        CorpoSessoes(
            estado = estado,
            outras = outras,
            ocupado = ocupado,
            agoraMs = vm.agoraMs(),
            focoIntroducao = focoIntroducao,
            introducaoFocavel = introFoco.focavel,
            onIntroFoco = { focado -> introFoco = introMudouFoco(introFoco, focado) },
            focosEncerrar = focosEncerrar,
            onTentarDeNovo = { lancar { vm.carregar() } },
            onEncerrar = { alvo = it },
            onEncerrarTodas = { todas = true },
        )
    }

    DialogosSessoes(
        alvo = alvo,
        todas = todas,
        quantidadeOutras = outras.size,
        onCancelarUma = { alvo = null },
        onCancelarTodas = { todas = false },
        onConfirmarUma = { sessao ->
            alvo = null
            lancar {
                val ok = vm.encerrar(sessao.id)
                val idsDepois = idsOutrasSessoes(vm.estado.value.itens)
                focoPendente = focoDepoisDeEncerrarSessao(sessao.id, idsOutras, idsDepois, ok)
            }
        },
        onConfirmarTodas = { todas = false; lancar { if (vm.encerrarOutras()) focoPendente = "titulo" } },
    )
}

@Composable
private fun AplicarFocoSessao(
    estado: EstadoSessoesConta,
    pedido: String?,
    introFocavel: Boolean,
    focoIntroducao: FocusRequester,
    focosEncerrar: Map<String, FocusRequester>,
    onPedirIntro: () -> Unit,
    onAplicado: () -> Unit,
) {
    LaunchedEffect(estado.encerrandoId, estado.encerrandoTodas, estado.itens, pedido, introFocavel) {
        if (pedido == null || estado.encerrandoId != null || estado.encerrandoTodas) return@LaunchedEffect
        val botao = focosEncerrar[pedido]
        val usarIntro = deveFocarIntroducao(pedido, botao != null)
        if (usarIntro && !introFocavel) {
            onPedirIntro()
            return@LaunchedEffect
        }
        if (usarIntro) withFrameNanos { }
        val destino = if (usarIntro) focoIntroducao else botao ?: focoIntroducao
        runCatching { destino.requestFocus() }
        onAplicado()
    }
}

@Composable
private fun CorpoSessoes(
    estado: EstadoSessoesConta,
    outras: List<SessaoConta>,
    ocupado: Boolean,
    agoraMs: Long,
    focoIntroducao: FocusRequester,
    introducaoFocavel: Boolean,
    onIntroFoco: (Boolean) -> Unit,
    focosEncerrar: MutableMap<String, FocusRequester>,
    onTentarDeNovo: () -> Unit,
    onEncerrar: (SessaoConta) -> Unit,
    onEncerrarTodas: () -> Unit,
) {
    when {
        estado.carregando -> Box(
            Modifier.fillMaxSize().semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "Carregando sessões"
            },
        ) { Carregando() }
        estado.erro != null && estado.itens.isEmpty() ->
            Box(Modifier.fillMaxSize().semantics { liveRegion = LiveRegionMode.Assertive }) {
                Aviso("Não foi possível carregar as sessões.", null, "Tentar de novo", onAcao = onTentarDeNovo)
            }
        else -> ListaSessoes(
            estado = estado,
            outras = outras,
            ocupado = ocupado,
            agoraMs = agoraMs,
            focoIntroducao = focoIntroducao,
            introducaoFocavel = introducaoFocavel,
            onIntroFoco = onIntroFoco,
            focosEncerrar = focosEncerrar,
            onEncerrar = onEncerrar,
            onEncerrarTodas = onEncerrarTodas,
        )
    }
}

@Composable
private fun ListaSessoes(
    estado: EstadoSessoesConta,
    outras: List<SessaoConta>,
    ocupado: Boolean,
    agoraMs: Long,
    focoIntroducao: FocusRequester,
    introducaoFocavel: Boolean,
    onIntroFoco: (Boolean) -> Unit,
    focosEncerrar: MutableMap<String, FocusRequester>,
    onEncerrar: (SessaoConta) -> Unit,
    onEncerrarTodas: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Veja onde sua conta está conectada e encerre sessões que você não reconhece.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .focusRequester(focoIntroducao)
                .onFocusChanged { onIntroFoco(it.isFocused) }
                .focusable(enabled = introducaoFocavel),
        )
        estado.erroAcao?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        estado.itens.forEachIndexed { indice, sessao ->
            if (indice > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ItemSessao(
                sessao = sessao,
                agoraMs = agoraMs,
                ocupado = ocupado,
                encerrando = estado.encerrandoId == sessao.id,
                focoEncerrar = focosEncerrar.getOrPut(sessao.id) { FocusRequester() },
                onEncerrar = { onEncerrar(sessao) },
            )
        }
        if (outras.isEmpty()) {
            Text(
                "Nenhuma outra sessão ativa.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            OutlinedButton(
                onClick = onEncerrarTodas,
                enabled = !ocupado,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (estado.encerrandoTodas) "Encerrando…" else "Encerrar todas as outras") }
            Text(
                "Os agentes MCP conectados não são afetados. " +
                    "Para gerenciá-los, use a versão web, em Perfil > Integrações > MCP.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DialogosSessoes(
    alvo: SessaoConta?,
    todas: Boolean,
    quantidadeOutras: Int,
    onCancelarUma: () -> Unit,
    onCancelarTodas: () -> Unit,
    onConfirmarUma: (SessaoConta) -> Unit,
    onConfirmarTodas: () -> Unit,
) {
    alvo?.let { sessao ->
        val nome = nomeDispositivoSessao(sessao.dispositivo)
        AlertDialog(
            onDismissRequest = onCancelarUma,
            title = { Text("Encerrar sessão?") },
            text = {
                Text(
                    "A sessão em $nome será encerrada. " +
                        "O acesso nesse dispositivo termina em até 15 minutos, e será preciso entrar de novo.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onConfirmarUma(sessao) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Encerrar sessão") }
            },
            dismissButton = { TextButton(onClick = onCancelarUma) { Text("Cancelar") } },
        )
    }
    if (todas) {
        AlertDialog(
            onDismissRequest = onCancelarTodas,
            title = { Text("Encerrar todas as outras sessões?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(mensagemEncerrarTodasSessoes(quantidadeOutras))
                    Text("Para gerenciar os agentes MCP, use a versão web, em Perfil > Integrações > MCP.")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmarTodas,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Encerrar todas as outras") }
            },
            dismissButton = { TextButton(onClick = onCancelarTodas) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun ItemSessao(
    sessao: SessaoConta,
    agoraMs: Long,
    ocupado: Boolean,
    encerrando: Boolean,
    focoEncerrar: FocusRequester,
    onEncerrar: () -> Unit,
) {
    val nome = nomeDispositivoSessao(sessao.dispositivo)
    val paleta = Rotina.cores
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(nome, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                if (sessao.atual) Etiqueta("Este dispositivo", paleta.accentSoft, paleta.accent)
            }
            Text(
                if (sessao.atual) "Ativa agora" else textoUltimaRenovacaoSessao(sessao.ultimoUsoEm, agoraMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                textoEntrouEmSessao(sessao.iniciadaEm),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!sessao.atual) {
            TextButton(
                onClick = onEncerrar,
                enabled = !ocupado,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .focusRequester(focoEncerrar)
                    .semantics { contentDescription = "Encerrar sessão em $nome" },
            ) { Text(if (encerrando) "Encerrando…" else "Encerrar") }
        }
    }
}
