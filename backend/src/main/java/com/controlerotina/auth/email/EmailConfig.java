package com.controlerotina.auth.email;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(EmailProperties.class)
public class EmailConfig {

    @Bean
    EnviadorEmail enviadorEmail(EmailProperties properties, RestClient.Builder builder, Environment env) {
        return properties.resendAtivo()
                ? new ResendEnviadorEmail(properties, builder)
                : new LogEnviadorEmail(env.acceptsProfiles(Profiles.of("local", "test")));
    }
}
