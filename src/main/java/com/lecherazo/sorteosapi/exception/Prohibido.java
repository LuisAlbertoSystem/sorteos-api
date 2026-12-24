package com.lecherazo.sorteosapi.exception;

import org.springframework.http.HttpStatus;

/** 403: no tienes permiso (por ejemplo, el recurso es de otra persona). */
public class Prohibido extends ApiException {

    public Prohibido(String mensaje) {
        super(HttpStatus.FORBIDDEN, mensaje);
    }
}
