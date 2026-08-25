package com.lecherazo.sorteosapi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SorteosApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(SorteosApiApplication.class, args);
    }
}