package com.controlerotina.config.ratelimit;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** trustedProxies: CIDRs cujo X-Real-IP e aceito (loopback sempre confiavel); ausente ou vazio = rede Docker do Nginx. */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        int requestsPerMinute,
        List<String> trustedProxies
) {

    public RateLimitProperties {
        trustedProxies = trustedProxies == null || trustedProxies.isEmpty() ? List.of("172.16.0.0/12") : List.copyOf(trustedProxies);
    }
}
