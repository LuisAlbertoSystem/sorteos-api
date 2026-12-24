package com.lecherazo.sorteosapi.exception;

import org.springframework.http.HttpStatus;

/** Error de negocio con el código HTTP que le corresponde. El mensaje se muestra tal cual al usuario. */
public class ApiException extends RuntimeException {

    private final HttpStatus estado;

    public ApiException(HttpStatus estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }

    public HttpStatus getEstado() {
        return estado;
    }
}
