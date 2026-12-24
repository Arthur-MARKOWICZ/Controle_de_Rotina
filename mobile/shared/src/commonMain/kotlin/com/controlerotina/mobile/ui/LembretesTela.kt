package com.controlerotina.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.controlerotina.mobile.AppDependencias
import com.controlerotina.mobile.dominio.MAX_HORARIOS_HABITOS
import com.controlerotina.mobile.dominio.ERRO_CARREGAR_HABITOS
import com.controlerotina.mobile.dominio.ROTULO_RECOLHER
import com.controlerotina.mobile.dominio.avisoDaAdicao
import com.controlerotina.mobile.dominio.textoContadorHorarios
import com.controlerotina.mobile.dominio.textoIntervalo
import com.controlerotina.mobile.dominio.textoVerTodos
import com.controlerotina.mobile.dominio.TipoLembrete
import com.controlerotina.mobile.dominio.ITENS_FALTANTES_RECOLHIDO
import com.controlerotina.mobile.lembrete.EstadoHabitosFaltam
import com.controlerotina.mobile.lembrete.EstadoLembretes
import com.controlerotina.mobile.lembrete.FaltantesHoje
import com.controlerotina.mobile.lembrete.StatusHabitos
import com.controlerotina.mobile.lembrete.textoStatusHabitos
import com.controlerotina.mobile.dominio.formatarHorario
import com.controlerotina.mobile.lembrete.EstadoLembrete
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime

private fun TipoLembrete.titulo() = when (this) {
    TipoLembrete.RESUMO -> "Resumo do dia"
    TipoLembrete.PRAZO -> "Prazo amanhã"
}

private fun TipoLembrete.descricao() = when (this) {
    TipoLembrete.RESUMO -> "Como está o plano de hoje e qual o próximo bloco."
    TipoLembrete.PRAZO -> "Tarefas abertas que vencem no dia seguinte."
}

/** Perfil > Lembretes (spec mobile-lembretes). */
@Composable
fun LembretesTela(deps: AppDependencias, modifier: Modifier) {
    val vm = deps.lembretesVm
    val estado by vm.estado.collectAsState()
    val retornos by deps.retornosAoPrimeiroPlano.collectAsState()
    // Recarrega ao voltar das configurações do sistema (a permissão pode ter mudado).
    LaunchedEffect(retornos) { vm.carregar() }

    var explicarPara by remember { mutableStateOf<TipoLembrete?>(null) }
    var horarioPara by remember { mutableStateOf<TipoLembrete?>(null) }
    var explicarHabitos by remember { mutableStateOf(false) }
    var novoHorarioHabitos by remember { mutableStateOf(false) }
    var avisoHabitos by remember { mutableStateOf<String?>(null) }

    TelaDetalhe(
        "Lembretes",
        onVoltar = { deps.navegacao.voltar() },
        modifier = modifier,
        urlAjudaGuia = deps.urlAjudaSecao("habitos"),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "No máximo um aviso de cada tipo por dia, e só quando há algo a avisar. Sem internet no horário, o aviso do dia é pulado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            if (estado.bloqueado) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Notificações bloqueadas", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "O Android está bloqueando as notificações do Rotina. Libere nas configurações para receber os lembretes.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = vm::abrirConfiguracoes) { Text("Abrir configurações") }
                    }
                }
            }
            TipoLembrete.entries.forEach { tipo ->
                CartaoLembrete(
                    tipo = tipo,
                    estado = estado[tipo],
                    onAlternar = { ligar ->
                        when {
                            !ligar -> deps.escopo.launch { vm.desligar(tipo) }
                            vm.precisaPedirPermissao() -> explicarPara = tipo
                            else -> deps.escopo.launch { vm.ligar(tipo) }
                        }
                    },
                    onHorario = { horarioPara = tipo },
                )
            }
            CartaoHabitosPendentes(
                estado = estado.habitos,
                aviso = avisoHabitos,
                onGeral = { ligar ->
                    when {
                        !ligar -> deps.escopo.launch { vm.desligarHabitos() }
                        vm.precisaPedirPermissao() -> explicarHabitos = true
                        else -> deps.escopo.launch { vm.ligarHabitos() }
                    }
                },
                onAlternar = { hora, ligado -> deps.escopo.launch { vm.alternarHorarioHabitos(hora, ligado) } },
                onExcluir = { hora -> deps.escopo.launch { vm.removerHorarioHabitos(hora) } },
                onAdicionar = { avisoHabitos = null; novoHorarioHabitos = true },
            )
            CartaoAvisosHabito(estado.statusHabitos, vm::abrirConfiguracoes)
            CartaoFaltamHoje(estado, vm::expandir, vm::recolher, vm::anterior, vm::proxima)
        }
    }

    explicarPara?.let { tipo ->
        Confirmar(
            titulo = "Permitir notificações?",
            texto = "Para avisar no horário que você escolheu, o Rotina precisa poder mostrar notificações. Você pode desligar quando quiser.",
            confirmar = "Continuar",
            cancelar = "Agora não",
            onConfirmar = {
                explicarPara = null
                deps.escopo.launch { vm.ligar(tipo) }
            },
            onCancelar = { explicarPara = null },
        )
    }

    if (explicarHabitos) {
        Confirmar(
            titulo = "Permitir notificações?",
            texto = "Para avisar no horário que você escolheu, o Rotina precisa poder mostrar notificações. Você pode desligar quando quiser.",
            confirmar = "Continuar",
            cancelar = "Agora não",
            onConfirmar = {
                explicarHabitos = false
                deps.escopo.launch { vm.ligarHabitos() }
            },
            onCancelar = { explicarHabitos = false },
        )
    }

    if (novoHorarioHabitos) {
        DialogoHorario(
            inicial = LocalTime(18, 0),
            onEscolher = { h ->
                novoHorarioHabitos = false
                deps.escopo.launch {
                    avisoHabitos = avisoDaAdicao(vm.adicionarHorarioHabitos(h))
                }
            },
            onCancelar = { novoHorarioHabitos = false },
        )
    }

    horarioPara?.let { tipo ->
        DialogoHorario(
            inicial = estado[tipo].horario,
            onEscolher = { h ->
                horarioPara = null
                deps.escopo.launch { vm.mudarHorario(tipo, h) }
            },
            onCancelar = { horarioPara = null },
        )
    }
}

@Composable
private fun CartaoLembrete(
    tipo: TipoLembrete,
    estado: EstadoLembrete,
    onAlternar: (Boolean) -> Unit,
    onHorario: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tipo.titulo(), style = MaterialTheme.typography.titleSmall)
                    Text(tipo.descricao(), style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = estado.ligado,
                    onCheckedChange = onAlternar,
                    modifier = Modifier.semantics { contentDescription = "${tipo.titulo()}: ${if (estado.ligado) "ligado" else "desligado"}" },
                )
            }
            OutlinedButton(onClick = onHorario) { Text("Horário: ${formatarHorario(estado.horario)}") }
        }
    }
}

@Composable
private fun CartaoHabitosPendentes(
    estado: EstadoHabitosFaltam,
    aviso: String?,
    onGeral: (Boolean) -> Unit,
    onAlternar: (LocalTime, Boolean) -> Unit,
    onExcluir: (LocalTime) -> Unit,
    onAdicionar: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Hábitos pendentes", style = MaterialTheme.typography.titleSmall)
                    Text("Avisa o que ainda falta fazer hoje, só se faltar algo.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = estado.ligado,
                    onCheckedChange = onGeral,
                    modifier = Modifier.semantics { contentDescription = "Hábitos pendentes: ${if (estado.ligado) "ligado" else "desligado"}" },
                )
            }
            estado.horarios.forEach { h ->
                val hora = formatarHorario(h.hora)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(hora, style = MaterialTheme.typography.titleMedium)
                        Text("Só avisa se faltar algum hábito", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(
                        onClick = { onExcluir(h.hora) },
                        modifier = Modifier.semantics { contentDescription = "Excluir horário $hora" },
                    ) { Text("Excluir") }
                    Switch(
                        checked = h.ligado,
                        enabled = estado.ligado,
                        onCheckedChange = { onAlternar(h.hora, it) },
                        modifier = Modifier.semantics { contentDescription = "Horário $hora: ${if (h.ligado) "ligado" else "desligado"}" },
                    )
                }
            }
            val noLimite = estado.horarios.size >= MAX_HORARIOS_HABITOS
            OutlinedButton(onClick = onAdicionar, enabled = estado.ligado && !noLimite) { Text("+ Adicionar horário") }
            Text(
                textoContadorHorarios(estado.horarios.size),
                style = MaterialTheme.typography.bodySmall,
            )
            aviso?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun CartaoFaltamHoje(
    estado: EstadoLembretes,
    onExpandir: () -> Unit,
    onRecolher: () -> Unit,
    onAnterior: () -> Unit,
    onProxima: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val f = estado.faltantes) {
                FaltantesHoje.Carregando -> Text("Faltam hoje", style = MaterialTheme.typography.titleSmall)
                FaltantesHoje.Erro -> {
                    Text("Faltam hoje", style = MaterialTheme.typography.titleSmall)
                    Text(ERRO_CARREGAR_HABITOS, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                is FaltantesHoje.Pronto -> {
                    val pagina = estado.paginaFaltantes ?: return@Column
                    Text("Faltam hoje (${f.pendentes.size})", style = MaterialTheme.typography.titleSmall)
                    if (f.pendentes.isEmpty()) {
                        Text("Nada falta hoje.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        pagina.itens.forEach { Text(it.titulo, style = MaterialTheme.typography.bodyMedium) }
                        if (!estado.expandido && f.pendentes.size > ITENS_FALTANTES_RECOLHIDO) {
                            TextButton(onClick = onExpandir) { Text(textoVerTodos(f.pendentes.size)) }
                        }
                        if (estado.expandido) {
                            Text(textoIntervalo(pagina), style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onAnterior, enabled = pagina.temAnterior) { Text("Anterior") }
                                OutlinedButton(onClick = onProxima, enabled = pagina.temProxima) { Text("Próxima") }
                                TextButton(onClick = onRecolher) { Text(ROTULO_RECOLHER) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogoHorario(inicial: LocalTime, onEscolher: (LocalTime) -> Unit, onCancelar: () -> Unit) {
    val picker = rememberTimePickerState(initialHour = inicial.hour, initialMinute = inicial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Horário do lembrete") },
        text = { TimePicker(picker) },
        confirmButton = { TextButton(onClick = { onEscolher(LocalTime(picker.hour, picker.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    )
}

/** Linha de status dos avisos de cada hábito; quem edita os lembretes é a versão web. */
@Composable
private fun CartaoAvisosHabito(status: StatusHabitos, onAbrirConfiguracoes: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Avisos de cada hábito", style = MaterialTheme.typography.titleSmall)
            Text(textoStatusHabitos(status), style = MaterialTheme.typography.bodySmall)
            if (status.bloqueado) OutlinedButton(onClick = onAbrirConfiguracoes) { Text("Abrir configurações") }
        }
    }
}
