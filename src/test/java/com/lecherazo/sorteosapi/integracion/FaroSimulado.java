package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.exception.ServicioNoDisponible;
import com.lecherazo.sorteosapi.verificable.AlgoritmoLecherazos;
import com.lecherazo.sorteosapi.verificable.ClienteFaro;
import com.lecherazo.sorteosapi.verificable.ValorFaro;

import java.nio.charset.StandardCharsets;

/** Faro de mentira para las pruebas: una firma determinista por ronda, sin tocar la red. */
public class FaroSimulado implements ClienteFaro {

    public volatile boolean caido = false;
    public volatile String semilla = "semilla-de-prueba";

    @Override
    public ValorFaro obtener(long ronda) {
        if (caido) {
            throw new ServicioNoDisponible("Faro simulado caído");
        }
        String firma = AlgoritmoLecherazos.sha256Hex((semilla + ronda).getBytes(StandardCharsets.UTF_8));
        return new ValorFaro(ronda, AlgoritmoLecherazos.aleatoriedadDeFirma(firma), firma);
    }
}
