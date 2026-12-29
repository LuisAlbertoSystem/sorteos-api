package com.lecherazo.sorteosapi.verificable;

import com.lecherazo.sorteosapi.exception.ServicioNoDisponible;

/** Obtiene el valor de una ronda del faro de aleatoriedad. En las pruebas se reemplaza por uno simulado. */
public interface ClienteFaro {

    /**
     * @throws ServicioNoDisponible si no se pudo obtener un valor confiable (red caída, ronda aún
     *                              no emitida o endpoints que se contradicen)
     */
    ValorFaro obtener(long ronda);
}
