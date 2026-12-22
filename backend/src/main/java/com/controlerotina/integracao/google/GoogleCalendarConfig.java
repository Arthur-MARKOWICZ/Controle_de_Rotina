package com.controlerotina.integracao.google;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.controlerotina.integracao.TokenCifrador;

@Configuration
@EnableConfigurationProperties(GoogleCalendarProperties.class)
public class GoogleCalendarConfig {

    @Bean
    TokenCifrador googleTokenCifrador(GoogleCalendarProperties properties) {
        return new TokenCifrador(properties.tokenEncryptionKey());
    }

    /** Uma thread só: sincronizações do Google rodam uma de cada vez e nunca seguram a requisição (design D9). */
    @Bean(name = "googleSyncExecutor", destroyMethod = "shutdown")
    ExecutorService googleSyncExecutor() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "google-sync");
            t.setDaemon(true);
            return t;
        });
    }
}
