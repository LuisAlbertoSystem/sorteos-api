package com.lecherazo.sorteosapi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@EnableScheduling
public class SorteosApiApplication {

    public static void main(String[] args) {
        // Las fechas sin zona del contrato son hora de Lima: se fija antes de arrancar para que
        // funcione igual dentro y fuera de Docker (donde la JVM corre en UTC por defecto).
        String zona = System.getenv().getOrDefault("APP_ZONA_HORARIA", "America/Lima");
        TimeZone.setDefault(TimeZone.getTimeZone(zona));
        SpringApplication.run(SorteosApiApplication.class, args);
    }
}
