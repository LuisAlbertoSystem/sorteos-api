package com.lecherazo.sorteosapi.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
@EnableAsync
public class AppConfig {

    /** Reloj de la aplicación. Las fechas sin zona del contrato son hora de Lima. */
    @Bean
    public Clock reloj(@Value("${app.zona-horaria:America/Lima}") String zona) {
        return Clock.system(ZoneId.of(zona));
    }
}
