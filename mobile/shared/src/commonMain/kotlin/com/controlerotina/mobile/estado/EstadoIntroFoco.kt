package com.controlerotina.mobile.estado

data class EstadoIntroFoco(
    val focavel: Boolean = false,
    val recebeuFoco: Boolean = false,
)

fun pedirFocoIntroducao(estado: EstadoIntroFoco): EstadoIntroFoco =
    estado.copy(focavel = true)

fun introMudouFoco(estado: EstadoIntroFoco, focado: Boolean): EstadoIntroFoco =
    when {
        focado -> estado.copy(focavel = true, recebeuFoco = true)
        !estado.recebeuFoco -> estado
        else -> EstadoIntroFoco()
    }

fun deveFocarIntroducao(pedido: String, botaoPresente: Boolean): Boolean =
    pedido == "titulo" || !botaoPresente
