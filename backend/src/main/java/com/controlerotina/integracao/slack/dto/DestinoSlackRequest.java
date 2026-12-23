package com.controlerotina.integracao.slack.dto;

import org.jspecify.annotations.Nullable;

/** {@code canal} nulo = mensagem direta. */
public record DestinoSlackRequest(@Nullable String canal) {
}
