package com.lecherazo.sorteosapi.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Todo lo necesario para que cualquiera recalcule el sorteo: lecherazos-v1 (un ganador) o
 * lecherazos-v2 (varias posiciones, en {@link #posiciones}).
 */
@Data
public class VerificacionDTO {
    private String algoritmo;
    private Long sorteoId;
    private String estado;
    private String metodo;
    private List<Integer> numeros;
    private String hashParticipantes;
    private String cadenaFaro;
    private Long rondaFaro;
    private LocalDateTime rondaFaroFecha;
    private String aleatoriedad;
    private String firma;
    private Integer intentos;
    private Integer indiceGanador;
    private Integer numeroGanador;
    private String modalidad;
    private Integer cantidadGanadores;
    private Integer suplentes;
    /** Solo lecherazos-v2: cada posición con su índice dentro de la lista que quedaba. */
    private List<Posicion> posiciones = List.of();

    public record Posicion(int posicion, int numero, int indice, int intentos) {
    }
}
