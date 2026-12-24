package com.lecherazo.sorteosapi.exception;

import org.springframework.http.HttpStatus;

/** 503: un servicio externo (por ejemplo, el faro de aleatoriedad) no respondió bien. */
public class ServicioNoDisponible extends ApiException {

    public ServicioNoDisponible(String mensaje) {
        super(HttpStatus.SERVICE_UNAVAILABLE, mensaje);
    }
}
