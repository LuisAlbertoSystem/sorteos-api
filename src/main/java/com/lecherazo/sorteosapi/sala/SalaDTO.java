package com.lecherazo.sorteosapi.sala;

import com.lecherazo.sorteosapi.dto.ResultadoDTO;

import java.util.List;

/**
 * Estado público de la sala en vivo. Los tiempos van en milisegundos desde 1970 (UTC) para que el
 * navegador corrija la diferencia con su reloj usando {@code ahoraMs}.
 *
 * @param inicioFuncionMs cuándo empieza la función (resultado + 3 s); null si aún no hay resultado
 * @param gotas           quienes participan (alias, o nombre abreviado) con su cantidad de números;
 *                        null si el navegador ya tiene la lista de esa {@code listaVersion}
 * @param nuevos          los últimos en entrar (salas gratuitas abiertas), para darles la bienvenida
 * @param cierreMs        hora programada de cierre de inscripciones, si la hay
 * @param premiosPuestos  cofre: el nombre del premio de cada puesto (puede venir vacío)
 * @param yapas           cuántas posiciones de Yapa tiene la sala (0 = sin Yapa)
 * @param yapa            quienes salieron en la Yapa; vacío hasta que el anfitrión la revela
 */
public record SalaDTO(
        long sorteoId,
        String titulo,
        String premio,
        String imagenUrl,
        String modalidad,
        String acceso,
        String codigo,
        String estado,
        int cantidadGanadores,
        int suplentes,
        int totalNumeros,
        long vendidos,
        long ahoraMs,
        Long cierreMs,
        Long rondaFaro,
        Long rondaFaroMs,
        Long inicioFuncionMs,
        int personas,
        int numeros,
        String listaVersion,
        List<Gota> gotas,
        List<Nuevo> nuevos,
        List<ResultadoDTO> resultados,
        int espectadores,
        List<SalaEnVivo.Reaccion> reacciones,
        List<String> premiosPuestos,
        int yapas,
        String premioYapa,
        boolean yapaRevelada,
        List<ResultadoDTO> yapa) {

    public record Gota(String nombre, int numeros) {
    }

    public record Nuevo(long id, String nombre, int numero) {
    }

    SalaDTO conVivo(long ahora, boolean sinGotas, int espectadores, List<SalaEnVivo.Reaccion> reacciones) {
        return new SalaDTO(sorteoId, titulo, premio, imagenUrl, modalidad, acceso, codigo, estado, cantidadGanadores,
                suplentes, totalNumeros, vendidos, ahora, cierreMs, rondaFaro, rondaFaroMs, inicioFuncionMs, personas,
                numeros, listaVersion, sinGotas ? null : gotas, nuevos, resultados, espectadores, reacciones,
                premiosPuestos, yapas, premioYapa, yapaRevelada, yapa);
    }
}
