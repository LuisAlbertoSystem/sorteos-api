package com.lecherazo.sorteosapi.verificable;

/** Valor emitido por el faro para una ronda: firma BLS y su aleatoriedad (sha256 de la firma), en hexadecimal. */
public record ValorFaro(long ronda, String aleatoriedad, String firma) {
}
