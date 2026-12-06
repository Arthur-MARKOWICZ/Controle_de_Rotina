package com.controlerotina.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.controlerotina.mobile.AppDependencias
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.dominio.MENSAGEM_VALOR_INVALIDO
import com.controlerotina.mobile.dominio.formatarMinutos
import com.controlerotina.mobile.dominio.interpretarValorExato
import com.controlerotina.mobile.estado.Destino
import com.controlerotina.mobile.estado.HabitosViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitosTela(vm: HabitosViewModel, deps: AppDependencias, modifier: Modifier) {
    val estado by vm.estado.collectAsState()
    val versao by deps.sessaoAtiva.versao.collectAsState()
    val retornos by deps.retornosAoPrimeiroPlano.collectAsState()
    val conclusoes by vm.conclusoes.estado.collectAsState()
    val lancar: (suspend () -> Unit) -> Unit = { acao -> vm.escopo.launch { acao() } }
    val novo = { deps.navegacao.abrir(Destino.HabitoForm(null)) }
    val editar = { id: String -> deps.navegacao.abrir(Destino.HabitoForm(id)) }

    LaunchedEffect(versao, retornos) { vm.carregar() }
    HapticoDeConclusao(conclusoes.sinais)

    PullToRefreshBox(
        isRefreshing = estado.atualizando,
        onRefresh = { lancar { vm.carregar(puxando = true) } },
        modifier = modifier.fillMaxSize(),
    ) {
        when {
            estado.carregando -> Carregando()
            estado.erro != null && estado.habitos.isEmpty() ->
                Aviso("Não foi possível carregar os hábitos", estado.erro, "Tentar de novo") { lancar { vm.carregar() } }
            estado.habitos.isEmpty() ->
                Aviso("Nenhum hábito para hoje", "Crie um hábito para ele entrar no seu plano.", "Novo hábito", onAcao = novo)
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                val feitos = estado.habitos.count { it.cumprido }
                item {
                    Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Subtitulo("$feitos de ${estado.habitos.size} cumpridos hoje") }
                        OutlinedButton(onClick = novo) { Text("Novo hábito") }
                    }
                }
                items(estado.habitos, key = { it.id }) { h ->
                    if (h.ehMetrica) {
                        HabitoMetricaCard(
                            h,
                            modifier = Modifier.animateItem().clickable(onClickLabel = "Editar hábito") { editar(h.id) },
                            efeito = conclusoes.metricas[h.id],
                            onFimEfeito = { seq -> vm.finalizarEfeitoMetrica(h.id, seq) },
                            onLancar = { delta -> lancar { vm.lancar(h, delta) } },
                            onValorExato = { texto ->
                                if (interpretarValorExato(texto) == null) {
                                    MENSAGEM_VALOR_INVALIDO
                                } else {
                                    lancar { vm.definirValor(h, texto) }
                                    null
                                }
                            },
                        )
                        return@items
                    }
                    HabitoCard(
                        h,
                        concluindo = h.id in conclusoes.ids,
                        ganhoXp = conclusoes.ganhos[h.id],
                        onFimConclusao = { lancar { vm.finalizarConclusao(h.id) } },
                        modifier = Modifier.animateItem().clickable(onClickLabel = "Editar hábito") { editar(h.id) },
                        podeAgir = vm.podeAgir(h) && h.id !in conclusoes.ids,
                        desabilitado = estado.ocupado != null,
                        onIniciar = { lancar { vm.iniciar(h) } },
                        onConcluir = { lancar { vm.concluir(h) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitoCard(
    h: HabitoDoDia,
    concluindo: Boolean,
    ganhoXp: Int?,
    onFimConclusao: () -> Unit,
    modifier: Modifier,
    podeAgir: Boolean,
    desabilitado: Boolean,
    onIniciar: () -> Unit,
    onConcluir: () -> Unit,
) {
    val cores = MaterialTheme.colorScheme
    ConclusaoCard(
        ativo = concluindo,
        ganhoXp = ganhoXp,
        parcial = false,
        onFim = onFimConclusao,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(h.titulo, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val selo = if (concluindo) seloDaConclusao(h.duracaoMinutos) else null
                when {
                    selo != null -> SeloConclusao(selo)
                    h.cumprido -> Etiqueta("Cumprido", Rotina.cores.sucessoFundo, Rotina.cores.sucesso)
                    h.emAndamento != null -> Etiqueta("Em andamento", cores.primary.copy(alpha = 0.15f), cores.primary)
                }
            }
            Text(
                listOfNotNull(
                    formatarMinutos(h.duracaoMinutos),
                    h.horarioPreferencial?.take(5),
                    "sequência de ${h.streakAtual} ${if (h.streakAtual == 1) "dia" else "dias"}",
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
            if (podeAgir) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onIniciar, enabled = !desabilitado) { Text("Iniciar") }
                    OutlinedButton(onClick = onConcluir, enabled = !desabilitado) { Text("Concluir") }
                }
            }
        }
    }
    }
}
