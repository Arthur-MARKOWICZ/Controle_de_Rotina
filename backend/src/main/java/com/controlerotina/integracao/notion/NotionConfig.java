package com.controlerotina.integracao.notion;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.controlerotina.integracao.TokenCifrador;

@Configuration
@EnableConfigurationProperties(NotionProperties.class)
public class NotionConfig {

    @Bean
    TokenCifrador notionTokenCifrador(NotionProperties properties) {
        return new TokenCifrador(properties.tokenEncryptionKey());
    }
}
