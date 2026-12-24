package com.controlerotina.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

@Composable
fun AjudaContextualBotao(
    secao: String,
    tituloTela: String,
    urlGuia: String,
) {
    var aberto by remember { mutableStateOf(false) }
    IconButton(onClick = { aberto = true }, modifier = Modifier.size(48.dp)) {
        Icon(
            Icons.Filled.Info,
            contentDescription = "Ajuda sobre $tituloTela",
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
    if (aberto) {
        AjudaBottomSheet(
            secao = secao,
            urlGuia = urlGuia,
            onFechar = { aberto = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AjudaBottomSheet(
    secao: String,
    urlGuia: String,
    onFechar: () -> Unit,
) {
    val conteudo = ajudaContextualPorSecao(secao)
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onFechar,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (conteudo == null) {
                Text("Não há ajuda para esta tela.", color = MaterialTheme.colorScheme.onSurface)
            } else {
                Text(
                    "Como funciona: ${conteudo.tituloTela}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(conteudo.resumo, color = MaterialTheme.colorScheme.onSurface)
                Text("Como usar melhor", style = MaterialTheme.typography.labelLarge)
                conteudo.dicas.forEach { dica ->
                    Text("• $dica", color = MaterialTheme.colorScheme.onSurface)
                }
                Button(
                    onClick = {
                        uriHandler.openUri(urlGuia)
                        onFechar()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Abrir guia completo no navegador")
                }
            }
        }
    }
}
