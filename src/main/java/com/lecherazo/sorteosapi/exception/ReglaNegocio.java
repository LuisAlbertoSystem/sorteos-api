package com.lecherazo.sorteosapi.exception;

import org.springframework.http.HttpStatus;

/** 400: los datos son válidos pero incumplen una regla de negocio. */
public class ReglaNegocio extends ApiException {

    public ReglaNegocio(String mensaje) {
        super(HttpStatus.BAD_REQUEST, mensaje);
    }
}
