package com.lecherazo.sorteosapi.exception;

import org.springframework.http.HttpStatus;

/** 429: se superó un límite de peticiones. {@code reintentarEnSegundos} va en la cabecera Retry-After. */
public class DemasiadasPeticiones extends ApiException {

    private final long reintentarEnSegundos;

    public DemasiadasPeticiones(String mensaje, long reintentarEnSegundos) {
        super(HttpStatus.TOO_MANY_REQUESTS, mensaje);
        this.reintentarEnSegundos = Math.max(1, reintentarEnSegundos);
    }

    public long getReintentarEnSegundos() {
        return reintentarEnSegundos;
    }
}
