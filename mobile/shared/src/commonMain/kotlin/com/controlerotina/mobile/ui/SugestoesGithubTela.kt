package com.controlerotina.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.controlerotina.mobile.AppDependencias
import com.controlerotina.mobile.api.GithubSugestao
import com.controlerotina.mobile.dominio.linkIssueGithub
import com.controlerotina.mobile.estado.FormAceitarSugestao
import com.controlerotina.mobile.estado.SugestoesGithubViewModel
import kotlinx.coroutines.launch

/** Caixa de entrada de sugestões do GitHub (spec `ui-github-sugestao` / D6). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SugestoesGithubTela(deps: AppDependencias, modifier: Modifier) {
    val vm = deps.sugestoesGithubVm
    val estado by vm.estado.collectAsState()
    val aceitar by vm.aceitar.collectAsState()
    val retornos by deps.retornosAoPrimeiroPlano.collectAsState()
    var confirmarDescarte by remember { mutableStateOf<GithubSugestao?>(null) }
    val lancar: (suspend () -> Unit) -> Unit = { vm.escopo.launch { it() } }

    LaunchedEffect(retornos) { vm.recarregar() }
    TelaDetalhe(
        "Sugestões do GitHub",
        onVoltar = { deps.navegacao.voltar() },
        modifier = modifier, urlAjudaGuia = deps.urlAjudaSecao("sugestoes"),
    ) {
        PullToRefreshBox(
            isRefreshing = estado.atualizando,
            onRefresh = { lancar { vm.recarregar(puxando = true) } },
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                estado.carregando -> Carregando()
                estado.erro != null && estado.itens.isEmpty() ->
                    Aviso(
                        "Não foi possível carregar",
                        estado.erro,
                        "Tentar de novo",
                    ) { lancar { vm.recarregar() } }
                estado.itens.isEmpty() ->
                    Aviso(
                        "Nenhuma sugestão pendente",
                        "Issues novas do GitHub aparecem aqui. Conecte o App pelo site se ainda não conectou.",
                    )
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(estado.itens, key = { it.id }) { item ->
                        SugestaoCard(
                            item = item,
                            ocupado = estado.ocupadoId == item.id,
                            onAceitar = { vm.abrirAceitar(item.id) },
                            onDescartar = { confirmarDescarte = item },
                        )
                    }
                }
            }
        }
    }

    if (aceitar.sugestaoId != null) {
        AceitarSugestaoSheet(vm, aceitar, onFechar = vm::fecharAceitar)
    }
    confirmarDescarte?.let { item ->
        Confirmar(
            titulo = "Descartar sugestão?",
            texto = "A issue ${item.githubRepo}#${item.githubIssueNumero} deixa de aparecer na caixa. Não cria tarefa.",
            confirmar = "Descartar",
            onConfirmar = {
                confirmarDescarte = null
                lancar { vm.descartar(item.id) }
            },
            onCancelar = { confirmarDescarte = null },
        )
    }
}

@Composable
private fun SugestaoCard(
    item: GithubSugestao,
    ocupado: Boolean,
    onAceitar: () -> Unit,
    onDescartar: () -> Unit,
) {
    val link = linkIssueGithub(item.url, item.githubIssueNumero, item.githubRepo)
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.titulo, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(item.projetoNome, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${item.githubRepo}#${item.githubIssueNumero}",
                style = MaterialTheme.typography.labelMedium,
            )
            link?.let {
                val uriHandler = LocalUriHandler.current
                TextButton(
                    onClick = { uriHandler.openUri(it.url) },
                    modifier = Modifier.semantics { contentDescription = it.descricao },
                ) { Text(it.rotulo) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAceitar, enabled = !ocupado) { Text("Aceitar") }
                OutlinedButton(onClick = onDescartar, enabled = !ocupado) { Text("Descartar") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AceitarSugestaoSheet(
    vm: SugestoesGithubViewModel,
    form: FormAceitarSugestao,
    onFechar: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onFechar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Aceitar sugestão", style = MaterialTheme.typography.titleLarge)
            Text("Cria uma tarefa a partir da issue. Ajuste duração e prioridade se quiser.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = form.duracao,
                onValueChange = { v -> vm.alterarAceitar { it.copy(duracao = v) } },
                label = { Text("Duração em minutos") },
                singleLine = true,
                enabled = !form.enviando,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            SeletorPrioridade(form.prioridade, permiteNenhuma = false) { pr ->
                if (pr != null) vm.alterarAceitar { it.copy(prioridade = pr) }
            }
            form.erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = { vm.escopo.launch { if (vm.confirmarAceitar()) onFechar() } },
                enabled = !form.enviando,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (form.enviando) "Aceitando…" else "Criar tarefa") }
        }
    }
}
