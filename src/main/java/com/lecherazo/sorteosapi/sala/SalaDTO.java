package com.lecherazo.sorteosapi.sala;

import com.lecherazo.sorteosapi.dto.ResultadoDTO;

import java.util.List;

/**
 * Estado público de la sala en vivo. Los tiempos van en milisegundos desde 1970 (UTC) para que el
 * navegador corrija la diferencia con su reloj usando {@code ahoraMs}.
 *
 * @param inicioFuncionMs cuándo empieza la función de la lluvia (resultado + 3 s); null si aún no hay resultado
 * @param gotas           quienes participan, con el nombre abreviado y su cantidad de números
 */
public record SalaDTO(
        long sorteoId,
        String titulo,
        String premio,
        String modalidad,
        String estado,
        int cantidadGanadores,
        int suplentes,
        int totalNumeros,
        long vendidos,
        long ahoraMs,
        Long rondaFaro,
        Long rondaFaroMs,
        Long inicioFuncionMs,
        int personas,
        int numeros,
        List<Gota> gotas,
        List<ResultadoDTO> resultados,
        int espectadores,
        List<SalaEnVivo.Reaccion> reacciones) {

    public record Gota(String nombre, int numeros) {
    }
}
