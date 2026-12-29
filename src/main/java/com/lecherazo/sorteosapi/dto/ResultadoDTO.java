package com.lecherazo.sorteosapi.dto;

/**
 * Una posición pública del sorteo: premio (1..cantidadGanadores) o suplente. Solo el nombre
 * abreviado («Ana M.»), igual que el ganador del sorteo clásico.
 */
public record ResultadoDTO(int posicion, int numero, String nombre, boolean premio) {
}
