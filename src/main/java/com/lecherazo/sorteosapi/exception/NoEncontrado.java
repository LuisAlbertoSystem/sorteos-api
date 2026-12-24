package com.lecherazo.sorteosapi.exception;

import org.springframework.http.HttpStatus;

/** 404: el recurso pedido no existe. */
public class NoEncontrado extends ApiException {

    public NoEncontrado(String mensaje) {
        super(HttpStatus.NOT_FOUND, mensaje);
    }
}
