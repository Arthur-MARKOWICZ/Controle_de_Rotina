package com.controlerotina.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.controlerotina.mobile.api.EstadoMetrica
import com.controlerotina.mobile.api.HabitoDoDia
import com.controlerotina.mobile.dominio.fracaoMetrica
import com.controlerotina.mobile.dominio.rotuloEstadoMetrica
import com.controlerotina.mobile.estado.EfeitoMetrica

/** Card do hábito por quantidade: valor/meta, +1/+5/−1, valor exato por toque, estado e XP do dia. */
@Composable
internal fun HabitoMetricaCard(
    h: HabitoDoDia,
    modifier: Modifier,
    /** Efeito do último lançamento confirmado (chip "+N XP" e/ou celebração), ou `null`. */
    efeito: EfeitoMetrica?,
    onFimEfeito: (seq: Int) -> Unit,
    onLancar: (Int) -> Unit,
    /** Devolve a mensagem de validação, ou `null` se o valor foi aceito. */
    onValorExato: (String) -> String?,
) {
    val meta = h.metaDiaria ?: 1
    val valor = h.valor ?: 0
    val unidade = h.unidade.orEmpty()
    val rotulo = rotuloEstadoMetrica(valor, meta)
    val xp = h.xpDoDia ?: 0
    var editando by remember { mutableStateOf(false) }

    ConclusaoCard(
        ativo = efeito != null,
        ganhoXp = efeito?.chipXp,
        parcial = false,
        onFim = { efeito?.let { onFimEfeito(it.seq) } },
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        celebrar = efeito?.celebrar == true,
        chave = efeito?.seq ?: 0,
    ) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(h.titulo, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (rotulo.isNotEmpty()) {
                    when (h.estado ?: EstadoMetrica.VAZIO) {
                        EstadoMetrica.COMPLETO -> Etiqueta(rotulo, Rotina.cores.sucessoFundo, Rotina.cores.sucesso)
                        else -> Etiqueta(rotulo, Rotina.cores.avisoFundo, Rotina.cores.aviso)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "$valor/$meta ${unidade}".trim(),
                    Modifier.clickable { editando = true },
                    style = MaterialTheme.typography.titleMedium,
                )
                if (xp > 0) Text("+$xp XP", color = Rotina.cores.xp, style = MaterialTheme.typography.labelMedium)
            }
            LinearProgressIndicator(progress = { fracaoMetrica(valor, meta) }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onLancar(-1) }, enabled = valor > 0) { Text("−1") }
                Button(onClick = { onLancar(1) }) { Text("+1") }
                Button(onClick = { onLancar(5) }) { Text("+5") }
            }
        }
    }
    }

    if (editando) {
        var texto by remember { mutableStateOf(valor.toString()) }
        var erro by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editando = false },
            title = { Text("Valor de hoje") },
            text = {
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it; erro = null },
                    singleLine = true,
                    isError = erro != null,
                    supportingText = erro?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val msg = onValorExato(texto)
                    if (msg == null) editando = false else erro = msg
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { editando = false }) { Text("Cancelar") } },
        )
    }
}
