package com.controlerotina.auth.dto;

import org.jspecify.annotations.Nullable;

/** Corpo opcional: o rótulo é validado (máx. 60) no service para devolver o título "Rótulo inválido". */
public record CodigoDispositivoRequest(@Nullable String rotulo) {
}
