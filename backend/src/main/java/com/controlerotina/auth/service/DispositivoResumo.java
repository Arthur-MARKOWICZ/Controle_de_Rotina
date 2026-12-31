package com.controlerotina.auth.service;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Resumo textual do cliente para a lista de sessões. Não autoriza nada e não usa IP.
 * {@code X-Cliente: android/<versão>} vira "App Android"; senão, navegador e SO do User-Agent.
 */
public final class DispositivoResumo {

    static final int TAMANHO_MAX_CABECALHO = 64;
    static final int TAMANHO_MAX_RESUMO = 80;
    private static final Pattern CLIENTE_ANDROID = Pattern.compile("^android/[A-Za-z0-9._+-]{1,40}$");

    private DispositivoResumo() {
    }

    public static String de(String xCliente, String userAgent) {
        if (clienteAndroidValido(xCliente)) {
            return "App Android";
        }
        return doUserAgent(userAgent);
    }

    static boolean clienteAndroidValido(String xCliente) {
        if (xCliente == null) {
            return false;
        }
        String valor = xCliente.trim();
        if (valor.isEmpty() || valor.length() > TAMANHO_MAX_CABECALHO) {
            return false;
        }
        return CLIENTE_ANDROID.matcher(valor).matches();
    }

    static String doUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return null;
        }
        String ua = userAgent.length() > 512 ? userAgent.substring(0, 512) : userAgent;
        String so = sistema(ua);
        String navegador = navegador(ua);
        String resumo;
        if (navegador != null && so != null) {
            resumo = navegador + " no " + so;
        } else if (navegador != null) {
            resumo = navegador;
        } else if (so != null) {
            resumo = "Navegador no " + so;
        } else {
            return null;
        }
        return resumo.length() > TAMANHO_MAX_RESUMO ? resumo.substring(0, TAMANHO_MAX_RESUMO) : resumo;
    }

    private static String navegador(String ua) {
        if (ua.contains("Edg/")) {
            return "Edge";
        }
        if (ua.contains("OPR/") || ua.contains("Opera")) {
            return "Opera";
        }
        if (ua.contains("SamsungBrowser/")) {
            return "Samsung Internet";
        }
        if (ua.contains("Firefox/") || ua.contains("FxiOS/")) {
            return "Firefox";
        }
        if (ua.contains("Chrome/") || ua.contains("CriOS/")) {
            return "Chrome";
        }
        if (ua.contains("Safari/")) {
            return "Safari";
        }
        return null;
    }

    private static String sistema(String ua) {
        String lower = ua.toLowerCase(Locale.ROOT);
        if (ua.contains("Windows")) {
            return "Windows";
        }
        if (ua.contains("Android")) {
            return "Android";
        }
        if (ua.contains("iPhone")) {
            return "iPhone";
        }
        if (ua.contains("iPad")) {
            return "iPad";
        }
        if (ua.contains("Mac OS X") || ua.contains("Macintosh")) {
            return "macOS";
        }
        if (lower.contains("cros")) {
            return "ChromeOS";
        }
        if (ua.contains("Linux")) {
            return "Linux";
        }
        return null;
    }
}
