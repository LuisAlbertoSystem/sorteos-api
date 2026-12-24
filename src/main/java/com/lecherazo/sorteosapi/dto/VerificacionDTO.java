package com.lecherazo.sorteosapi.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** Todo lo necesario para que cualquiera recalcule el sorteo (algoritmo lecherazos-v1). */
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
}
