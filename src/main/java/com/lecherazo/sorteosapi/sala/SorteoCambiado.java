package com.lecherazo.sorteosapi.sala;

/** Aviso de que un sorteo cambió de estado: la sala deja de usar su copia en memoria al confirmarse. */
public record SorteoCambiado(Long sorteoId) {
}
