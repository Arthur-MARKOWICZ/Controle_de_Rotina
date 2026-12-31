package com.controlerotina.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.controlerotina.mobile.AppDependencias
import com.controlerotina.mobile.api.DiaSemana
import com.controlerotina.mobile.api.TipoHabito
import com.controlerotina.mobile.dominio.AtalhoDias
import com.controlerotina.mobile.dominio.CampoHabito
import com.controlerotina.mobile.dominio.ValidacaoHabito
import com.controlerotina.mobile.dominio.formatarHorarioDigitado
import com.controlerotina.mobile.dominio.rotuloAntecedencia
import com.controlerotina.mobile.dominio.rotuloDia
import com.controlerotina.mobile.estado.EstadoHabitoForm
import com.controlerotina.mobile.estado.HabitoFormViewModel
import com.controlerotina.mobile.estado.META_INDISPONIVEL
import com.controlerotina.mobile.estado.SELETOR_METAS_BOTAO
import com.controlerotina.mobile.estado.SELETOR_METAS_TITULO
import com.controlerotina.mobile.estado.SELETOR_METAS_VAZIO
import kotlinx.coroutines.launch

private enum class Seletor { TAGS, OBJETIVOS }

private fun chaveDe(c: CampoHabito) = when (c) {
    CampoHabito.TITULO -> "titulo"
    CampoHabito.DESCRICAO -> "descricao"
    CampoHabito.UNIDADE -> "unidade"
    CampoHabito.META -> "meta"
    CampoHabito.DURACAO -> "duracao"
    CampoHabito.DIAS -> "dias"
    CampoHabito.HORARIO -> "horario"
}

internal fun textoPendencias(n: Int) = if (n == 1) "1 pendência" else "$n pendências"

/** Criar/editar hábito em tela cheia (spec `mobile-habito-formulario`, opção 3 do comparativo). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitoFormTela(id: String?, deps: AppDependencias, modifier: Modifier) {
    val vm = deps.habitoFormVm
    val estado by vm.estado.collectAsState()
    val lista = rememberLazyListState()
    val focos = remember { CampoHabito.entries.associateWith { FocusRequester() } }
    var seletor by remember { mutableStateOf<Seletor?>(null) }
    var confirmarExclusao by remember { mutableStateOf(false) }
    val escopo = deps.escopo

    LaunchedEffect(id) {
        if (!(vm.estado.value.aberto && vm.estado.value.id == id)) vm.abrir(id)
    }

    val v = estado.valores
    val metrica = v.tipo == TipoHabito.METRICA
    val chaves = buildList {
        add("titulo"); add("descricao"); add("tipo")
        if (metrica) { add("unidade"); add("meta") } else add("duracao")
        add("dias"); add("horario"); add("lembretes"); add("tags"); add("objetivos"); add("rodape")
    }

    // Foco e rolagem: ao salvar com erro (primeiro campo) e a cada toque no chip (próximo erro).
    LaunchedEffect(estado.foco) {
        val f = estado.foco ?: return@LaunchedEffect
        lista.animateScrollToItem(chaves.indexOf(chaveDe(f.campo)).coerceAtLeast(0))
        runCatching { focos.getValue(f.campo).requestFocus() }
    }

    val sair = { vm.limpar(); deps.navegacao.voltar(); Unit }

    TelaDetalhe(
        titulo = if (id == null) "Novo hábito" else "Editar hábito",
        onVoltar = { if (vm.pedirSaida()) sair() },
        modifier = modifier,
        urlAjudaGuia = deps.urlAjudaSecao("habitos"),
    ) {
        when {
            estado.carregando -> Carregando()
            estado.erroCarga != null -> Aviso("Não foi possível carregar o hábito", estado.erroCarga, "Tentar de novo") {
                escopo.launch { vm.abrir(id) }
            }
            else -> Column(Modifier.fillMaxSize().imePadding()) {
                if (estado.pendencias > 0) {
                    val descricao = "${textoPendencias(estado.pendencias)}. Toque para ir ao próximo campo com erro."
                    AssistChip(
                        onClick = vm::irParaProximoErro,
                        label = { Text(textoPendencias(estado.pendencias)) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics {
                            contentDescription = descricao
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    state = lista,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item("titulo") {
                        Campo(estado, CampoHabito.TITULO, focos, "Título", v.titulo) { t -> vm.alterar { it.copy(titulo = t) } }
                    }
                    item("descricao") {
                        Campo(estado, CampoHabito.DESCRICAO, focos, "Descrição (opcional)", v.descricao, singleLine = false) { t ->
                            vm.alterar { it.copy(descricao = t) }
                        }
                    }
                    item("tipo") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Tipo", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !metrica, enabled = estado.tipoEditavel,
                                    onClick = { vm.alterar { it.copy(tipo = TipoHabito.TEMPO) } },
                                    label = { Text("Por tempo") },
                                )
                                FilterChip(
                                    selected = metrica, enabled = estado.tipoEditavel,
                                    onClick = { vm.alterar { it.copy(tipo = TipoHabito.METRICA) } },
                                    label = { Text("Por quantidade") },
                                )
                            }
                            if (!estado.tipoEditavel) Text("O tipo não pode ser trocado depois de criado.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (metrica) {
                        item("unidade") {
                            Campo(estado, CampoHabito.UNIDADE, focos, "Unidade (ex.: páginas)", v.unidade) { t ->
                                vm.alterar { it.copy(unidade = t) }
                            }
                        }
                        item("meta") {
                            Campo(estado, CampoHabito.META, focos, "Alvo diário", v.meta, numerico = true) { t ->
                                vm.alterar { it.copy(meta = t.filter(Char::isDigit).take(6)) }
                            }
                        }
                    } else {
                        item("duracao") {
                            Campo(estado, CampoHabito.DURACAO, focos, "Duração em minutos", v.duracao, numerico = true) { t ->
                                vm.alterar { it.copy(duracao = t.filter(Char::isDigit).take(4)) }
                            }
                        }
                    }
                    item("dias") { SecaoDias(estado, focos.getValue(CampoHabito.DIAS), vm) }
                    item("horario") {
                        Column {
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Campo(
                                    estado, CampoHabito.HORARIO, focos, "Horário preferencial (HH:MM)", v.horario,
                                    numerico = true, modifier = Modifier.weight(1f),
                                ) { t -> vm.alterar { it.copy(horario = formatarHorarioDigitado(t)) } }
                                if (v.horario.isNotEmpty()) TextButton(onClick = { vm.alterar { it.copy(horario = "") } }) { Text("Limpar") }
                            }
                        }
                    }
                    item("lembretes") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Lembretes", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ValidacaoHabito.ANTECEDENCIAS_LEMBRETE.forEach { m ->
                                    FilterChip(
                                        selected = m in v.lembretes,
                                        enabled = estado.lembretesAtivos,
                                        onClick = { vm.alterar { it.copy(lembretes = if (m in it.lembretes) it.lembretes - m else it.lembretes + m) } },
                                        label = { Text(rotuloAntecedencia(m)) },
                                    )
                                }
                            }
                            if (!estado.lembretesAtivos) Text("Defina um horário para ativar os lembretes.", style = MaterialTheme.typography.bodySmall)
                            if (estado.avisoLembretes) {
                                Text(
                                    com.controlerotina.mobile.estado.AVISO_LEMBRETES_REMOVIDOS,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                        }
                    }
                    item("tags") {
                        ResumoSelecao("Tags", nomesDe(estado, Seletor.TAGS), "Escolher tags") { seletor = Seletor.TAGS }
                    }
                    item("objetivos") {
                        ResumoSelecao(SELETOR_METAS_TITULO, nomesDe(estado, Seletor.OBJETIVOS), SELETOR_METAS_BOTAO) {
                            seletor = Seletor.OBJETIVOS
                        }
                    }
                    item("rodape") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            estado.erroServidor?.let {
                                Text(
                                    it, color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                                )
                            }
                            Button(
                                onClick = {
                                    escopo.launch { if (vm.salvar()) sair() }
                                },
                                enabled = !estado.enviando,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(if (estado.enviando) "Salvando…" else "Salvar") }
                            if (estado.id != null) {
                                OutlinedButton(
                                    onClick = { confirmarExclusao = true },
                                    enabled = !estado.enviando,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Excluir hábito", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }

    seletor?.let { qual ->
        val tags = qual == Seletor.TAGS
        val itens = if (tags) {
            val conhecidos = estado.tags.map { it.id to it.nome }
            conhecidos + v.tagIds.filter { s -> conhecidos.none { it.first == s } }.map { it to (estado.nomesTags[it] ?: "Tag removida") }
        } else {
            val conhecidos = estado.objetivos.map { it.id to it.titulo }
            conhecidos + v.objetivoIds.filter { s -> conhecidos.none { it.first == s } }
                .map { it to (estado.titulosObjetivos[it] ?: META_INDISPONIVEL) }
        }
        SeletorMulti(
            titulo = if (tags) "Tags" else SELETOR_METAS_TITULO,
            vazio = if (tags) "Nenhuma tag ainda. Crie no site." else SELETOR_METAS_VAZIO,
            erro = estado.erroOpcoes,
            itens = itens,
            selecionados = if (tags) v.tagIds else v.objetivoIds,
            onAlternar = { if (tags) vm.alternarTag(it) else vm.alternarObjetivo(it) },
            onFechar = { seletor = null },
        )
    }

    if (confirmarExclusao) {
        Confirmar(
            titulo = "Excluir hábito?",
            texto = "“${estado.valores.titulo}” deixará de entrar no plano. Você pode restaurá-lo no site.",
            confirmar = "Excluir",
            onConfirmar = {
                confirmarExclusao = false
                escopo.launch { if (vm.excluir()) sair() }
            },
            onCancelar = { confirmarExclusao = false },
        )
    }

    if (estado.confirmandoSaida) {
        Confirmar(
            titulo = "Descartar alterações?",
            texto = "O que você mudou neste hábito ainda não foi salvo.",
            confirmar = "Descartar",
            onConfirmar = { vm.cancelarSaida(); sair() },
            onCancelar = vm::cancelarSaida,
        )
    }
}

private fun nomesDe(e: EstadoHabitoForm, qual: Seletor): List<String> =
    if (qual == Seletor.TAGS) {
        e.valores.tagIds.map { id -> e.tags.firstOrNull { it.id == id }?.nome ?: e.nomesTags[id] ?: "Tag removida" }
    } else {
        e.valores.objetivoIds.map { id -> e.objetivos.firstOrNull { it.id == id }?.titulo
            ?: e.titulosObjetivos[id] ?: META_INDISPONIVEL }
    }

@Composable
private fun Campo(
    estado: EstadoHabitoForm,
    campo: CampoHabito,
    focos: Map<CampoHabito, FocusRequester>,
    rotulo: String,
    valor: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    numerico: Boolean = false,
    onValor: (String) -> Unit,
) {
    val mensagem = estado.erros[campo]
    OutlinedTextField(
        value = valor,
        onValueChange = onValor,
        label = { Text(rotulo) },
        singleLine = singleLine,
        isError = mensagem != null,
        supportingText = mensagem?.let { { Text(it) } },
        keyboardOptions = if (numerico) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier.fillMaxWidth().focusRequester(focos.getValue(campo)),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecaoDias(estado: EstadoHabitoForm, primeiroAlvo: FocusRequester, vm: HabitoFormViewModel) {
    val mensagem = estado.erros[CampoHabito.DIAS]
    Column(
        Modifier.semantics { mensagem?.let { error(it) } },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Dias da semana", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AtalhoDias.entries.forEachIndexed { i, a ->
                FilterChip(
                    selected = estado.valores.dias == a.dias,
                    onClick = { vm.definirDias(a.dias) },
                    label = { Text(a.rotulo) },
                    modifier = if (i == 0) Modifier.focusRequester(primeiroAlvo) else Modifier,
                )
            }
            AssistChip(onClick = { vm.definirDias(emptySet()) }, label = { Text("Limpar") })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DiaSemana.entries.forEach { d ->
                FilterChip(
                    selected = d in estado.valores.dias,
                    onClick = { vm.definirDias(estado.valores.dias.let { if (d in it) it - d else it + d }) },
                    label = { Text(rotuloDia(d)) },
                )
            }
        }
        mensagem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResumoSelecao(titulo: String, nomes: List<String>, acao: String, onAbrir: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(titulo, style = MaterialTheme.typography.labelLarge)
        if (nomes.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                nomes.forEach { AssistChip(onClick = onAbrir, label = { Text(it) }) }
            }
        }
        OutlinedButton(onClick = onAbrir) { Text(if (nomes.isEmpty()) acao else "$acao (${nomes.size})") }
    }
}

/** Folha inferior de escolha múltipla (design D7). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeletorMulti(
    titulo: String,
    vazio: String,
    erro: String?,
    itens: List<Pair<String, String>>,
    selecionados: Set<String>,
    onAlternar: (String) -> Unit,
    onFechar: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onFechar) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (itens.isEmpty()) Text(vazio, style = MaterialTheme.typography.bodyMedium)
            itens.forEach { (id, nome) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = id in selecionados, onCheckedChange = { onAlternar(id) })
                    Text(nome, Modifier.weight(1f))
                }
            }
            TextButton(onClick = onFechar) { Text("Pronto") }
        }
    }
}
