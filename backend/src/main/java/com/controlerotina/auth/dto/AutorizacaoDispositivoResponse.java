package com.controlerotina.auth.dto;

import java.time.Instant;

public record AutorizacaoDispositivoResponse(String rotulo, String status, Instant criadoEm, Instant expiraEm) {
}
