package com.lecherazo.sorteosapi.gratis;

/**
 * @param alias       cómo te verán en la sala (si ya tienes cuenta, se usa tu nombre)
 * @param dispositivo identificador al azar que guarda el navegador, para no duplicarte
 */
public record UnirseDTO(String alias, String dispositivo) {
}
