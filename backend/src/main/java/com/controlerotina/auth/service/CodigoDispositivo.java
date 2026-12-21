package com.controlerotina.auth.service;

import java.security.SecureRandom;
import java.util.Locale;

/** Geração, normalização e hash dos códigos do fluxo de dispositivo. */
public final class CodigoDispositivo {

    // sem 0, O, 1, I, L
    private static final String ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private CodigoDispositivo() {
    }

    public static String gerarDeviceCode() {
        return TokenOpaco.gerar();
    }

    public static String gerarUserCode() {
        StringBuilder sb = new StringBuilder(9);
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                sb.append('-');
            }
            sb.append(ALFABETO.charAt(SECURE_RANDOM.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }

    public static String normalizarUserCode(String userCode) {
        if (userCode == null) {
            return "";
        }
        return userCode.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    public static String formatarUserCode(String normalizado) {
        return normalizado.substring(0, 4) + "-" + normalizado.substring(4);
    }

    public static String hashUserCode(String userCode) {
        return TokenOpaco.hash(normalizarUserCode(userCode));
    }

    public static String hashDeviceCode(String deviceCode) {
        return TokenOpaco.hash(deviceCode);
    }
}
