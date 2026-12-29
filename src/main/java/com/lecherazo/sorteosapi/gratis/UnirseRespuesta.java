package com.lecherazo.sorteosapi.gratis;

/**
 * @param token  sesión del invitado (o de la cuenta): con ella recupera su participación
 * @param nuevo  false si ya estaba dentro (entrar dos veces no duplica)
 */
public record UnirseRespuesta(String token, String alias, int numero, long sorteoId, boolean nuevo, boolean invitado) {
}
