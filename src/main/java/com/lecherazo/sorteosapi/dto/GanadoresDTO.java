package com.lecherazo.sorteosapi.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Una tarjeta del muro de ganadores: el sorteo, sus premios (con el nombre abreviado de quien
 * ganó) y la Yapa si ya se reveló. {@code verificable} indica si se puede comprobar en el navegador.
 */
public record GanadoresDTO(
        long sorteoId,
        String titulo,
        String premio,
        String acceso,
        String modalidad,
        LocalDateTime fecha,
        boolean verificable,
        List<String> premiosPuestos,
        String premioYapa,
        List<ResultadoDTO> ganadores,
        List<ResultadoDTO> yapa) {
}
