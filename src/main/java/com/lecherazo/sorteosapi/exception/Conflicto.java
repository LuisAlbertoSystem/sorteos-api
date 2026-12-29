package com.lecherazo.sorteosapi.exception;

import org.springframework.http.HttpStatus;

/** 409: la petición choca con el estado actual (número tomado, correo repetido, estado incorrecto). */
public class Conflicto extends ApiException {

    public Conflicto(String mensaje) {
        super(HttpStatus.CONFLICT, mensaje);
    }
}
