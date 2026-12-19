package com.controlerotina.config.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Contador por chave (IP) em janela fixa, sem cache distribuído.
 * Estado fica só em memória do processo — adequado a instância única / MVP.
 */
final class IpRateLimiter {

    static final long INTERVALO_VARREDURA_MILLIS = 1_000;

    private final int maxRequests;
    private final long windowMillis;
    private final Clock clock;

    private final ConcurrentMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong ultimaVarredura;

    IpRateLimiter(int maxRequests, Duration window, Clock clock) {
        if (maxRequests < 1) {
            throw new IllegalArgumentException("maxRequests deve ser >= 1");
        }
        this.maxRequests = maxRequests;
        this.windowMillis = window.toMillis();
        this.clock = clock;
        this.ultimaVarredura = new AtomicLong(clock.millis());
    }

    boolean tryAcquire(String key) {
        // ultimaVarredura ANTES do Clock: so um relogio que recua faz now < ultima (sem ping-pong entre threads)
        long ultima = ultimaVarredura.get();
        long now = clock.millis();
        varrerSeNecessario(ultima, now);
        // shortcut: sem teto de entradas (muitos IPs distintos no mesmo minuto inflam o mapa ate a proxima varredura); trocar por Caffeine com maximumSize se virar problema
        boolean[] allowed = {false};
        windows.compute(key, (ignored, current) -> {
            if (current == null || now - current.windowStartMillis >= windowMillis) {
                allowed[0] = true;
                return new Window(now, 1);
            }
            if (current.count >= maxRequests) {
                return current;
            }
            allowed[0] = true;
            return new Window(current.windowStartMillis, current.count + 1);
        });
        return allowed[0];
    }

    /** No maximo uma varredura por intervalo; o CAS garante um unico vencedor entre threads. */
    private void varrerSeNecessario(long ultima, long now) {
        // now < ultima: relogio recuou; varre e reinicia o marcador para nao travar ate o relogio alcancar
        if ((now < ultima || now - ultima >= INTERVALO_VARREDURA_MILLIS) && ultimaVarredura.compareAndSet(ultima, now)) {
            windows.values().removeIf(w -> now - w.windowStartMillis >= windowMillis);
        }
    }

    int size() {
        return windows.size();
    }

    private record Window(long windowStartMillis, int count) {
    }
}
