package com.lecherazo.sorteosapi.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/** Forma única de todos los errores: {@code {mensaje, campos?}}. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponseDTO(String mensaje, Map<String, String> campos) {

    public ErrorResponseDTO(String mensaje) {
        this(mensaje, null);
    }
}
