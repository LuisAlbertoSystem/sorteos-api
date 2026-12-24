package com.lecherazo.sorteosapi.exception;

import org.springframework.http.HttpStatus;

/** 401: credenciales incorrectas o sesión inválida. */
public class NoAutenticado extends ApiException {

    public NoAutenticado(String mensaje) {
        super(HttpStatus.UNAUTHORIZED, mensaje);
    }
}
