package com.controlerotina.auth.dto;

public record CodigoDispositivoResponse(String deviceCode, String userCode, int expiraEmSegundos, int intervaloSegundos) {
}
