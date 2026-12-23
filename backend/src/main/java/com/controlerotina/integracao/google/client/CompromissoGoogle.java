package com.controlerotina.integracao.google.client;

import java.time.Instant;

/** Trecho ocupado da agenda principal: só os horários, nada do conteúdo do evento. */
public record CompromissoGoogle(Instant inicio, Instant fim) {
}
