package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.verificable.ClienteFaro;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class ConfiguracionPruebas {

    @Bean
    @Primary
    public FaroSimulado faroSimulado() {
        return new FaroSimulado();
    }
}
