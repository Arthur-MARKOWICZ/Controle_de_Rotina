package com.controlerotina.config.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IpRateLimiterTest {

    private static final Instant INICIO = Instant.parse("2026-10-29T12:00:00Z");

    private MutableClock clock;
    private IpRateLimiter limiter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(INICIO);
        limiter = new IpRateLimiter(5, Duration.ofMinutes(1), clock);
    }

    @Test
    void devePermitirAteCincoRequestsNaMesmaJanela() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("10.0.0.1")).isTrue();
        }
    }

    @Test
    void deveBloquearSextaRequestNaMesmaJanela() {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire("10.0.0.1");
        }

        assertThat(limiter.tryAcquire("10.0.0.1")).isFalse();
    }

    @Test
    void deveLiberarNovamenteAposJanelaDeUmMinuto() {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire("10.0.0.1");
        }
        assertThat(limiter.tryAcquire("10.0.0.1")).isFalse();

        clock.advance(Duration.ofMinutes(1));

        assertThat(limiter.tryAcquire("10.0.0.1")).isTrue();
    }

    @Test
    void deveIsolarContadoresPorIp() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("10.0.0.1")).isTrue();
        }
        assertThat(limiter.tryAcquire("10.0.0.1")).isFalse();

        assertThat(limiter.tryAcquire("10.0.0.2")).isTrue();
    }

    @Test
    void deveRejeitarMaxRequestsMenorQueUm() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> new IpRateLimiter(0, Duration.ofMinutes(1), clock)
        ).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxRequests");
    }

    @Test
    void naoDeveLiberarUmMillisAntesDaJanela() {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire("10.0.0.1");
        }
        clock.advance(Duration.ofMinutes(1).minusMillis(1));
        assertThat(limiter.tryAcquire("10.0.0.1")).isFalse();
    }

    @Test
    void chaveVaziaDeveTerContadorProprio() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("")).isTrue();
        }
        assertThat(limiter.tryAcquire("")).isFalse();
        assertThat(limiter.tryAcquire("10.0.0.1")).isTrue();
    }

    private void preencher(int n, String prefixo) {
        for (int i = 0; i < n; i++) {
            limiter.tryAcquire(prefixo + i);
        }
    }

    @Test
    void deveDescartarJanelasVencidasNaVarredura() {
        preencher(1000, "a");
        assertThat(limiter.size()).isEqualTo(1000);

        clock.advance(Duration.ofMinutes(1));
        limiter.tryAcquire("novo");

        assertThat(limiter.size()).isEqualTo(1);
    }

    @Test
    void naoDeveZerarLimiteAtivoNaVarredura() {
        for (int i = 0; i < 6; i++) {
            limiter.tryAcquire("10.0.0.1");
        }
        clock.advance(Duration.ofSeconds(30)); // varre, mas a janela do IP ainda vale
        limiter.tryAcquire("outro");

        assertThat(limiter.size()).isEqualTo(2);
        assertThat(limiter.tryAcquire("10.0.0.1")).isFalse();
    }

    @Test
    void deveAceitarIpDescartadoEAbrirNovaJanela() {
        for (int i = 0; i < 6; i++) {
            limiter.tryAcquire("10.0.0.1");
        }
        clock.advance(Duration.ofMinutes(1));
        limiter.tryAcquire("outro");
        assertThat(limiter.size()).isEqualTo(1);

        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("10.0.0.1")).isTrue();
        }
        assertThat(limiter.tryAcquire("10.0.0.1")).isFalse();
    }

    @Test
    void janelaRenovadaNaoDeveSerRemovidaNaVarredura() {
        limiter.tryAcquire("10.0.0.1");
        clock.advance(Duration.ofMinutes(1));
        limiter.tryAcquire("10.0.0.1"); // renova a janela e varre no mesmo instante

        clock.advance(Duration.ofSeconds(2)); // nova varredura; a janela renovada nao venceu
        limiter.tryAcquire("outro");

        assertThat(limiter.size()).isEqualTo(2);
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("10.0.0.1")).isTrue();
        }
    }

    @Test
    void naoDeveVarrerMaisDeUmaVezPorSegundo() {
        limiter.tryAcquire("a");
        clock.advance(Duration.ofMinutes(1).minusMillis(1)); // ainda dentro da janela de "a"
        limiter.tryAcquire("b"); // varre (>1s), nada vencido
        clock.advance(Duration.ofMillis(1)); // "a" venceu, mas faz so 1ms da ultima varredura
        limiter.tryAcquire("c");

        assertThat(limiter.size()).isEqualTo(3);
    }

    @Test
    void relogioQueRecuaNaoDeveTravarAVarredura() {
        clock.advance(Duration.ofMinutes(10));
        limiter.tryAcquire("x"); // varre e marca t0+10min
        clock.advance(Duration.ofMinutes(-9)); // relogio recua para t0+1min
        limiter.tryAcquire("b"); // now < marcador: varre e reinicia o marcador

        clock.advance(Duration.ofMinutes(1)); // t0+2min: "b" venceu
        limiter.tryAcquire("c");

        assertThat(limiter.size()).isEqualTo(2); // "x" (janela no futuro) e "c"
    }

    @Test
    void deveAceitarExatamenteMaxRequestsNaMesmaChaveSobConcorrencia() throws Exception {
        int threads = 8;
        CountDownLatch largada = new CountDownLatch(1);
        AtomicInteger permitidas = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futuros = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                futuros.add(pool.submit(() -> {
                    largada.await();
                    for (int i = 0; i < 200; i++) {
                        if (limiter.tryAcquire("compartilhada")) {
                            permitidas.incrementAndGet();
                        }
                    }
                    return null;
                }));
            }
            largada.countDown();
            for (Future<?> f : futuros) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(permitidas.get()).isEqualTo(5);
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
