package com.controlerotina.integracao.slack;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.controlerotina.integracao.TokenCifrador;

@Configuration
@EnableConfigurationProperties(SlackProperties.class)
public class SlackConfig {

    @Bean
    TokenCifrador slackTokenCifrador(SlackProperties properties) {
        return new TokenCifrador(properties.tokenEncryptionKey());
    }
}
