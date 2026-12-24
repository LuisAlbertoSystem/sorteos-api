package com.lecherazo.sorteosapi.security;

import com.lecherazo.sorteosapi.exception.DemasiadasPeticiones;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limita cuántas veces se puede hacer una acción por clave (IP, correo, usuario) en una ventana de
 * tiempo fija. Todo en memoria y acotado: una limpieza programada borra las ventanas vencidas y
 * hay un tope de claves para que nadie pueda llenar la memoria inventando claves.
 */
@Component
public class LimitadorPeticiones {

    static final int MAX_CLAVES = 50_000;

    private record Ventana(long inicioMs, int cuenta) {
    }

    private final Map<String, Ventana> ventanas = new ConcurrentHashMap<>();
    private final Clock reloj;
    private final int maxClaves;

    public LimitadorPeticiones() {
        this(Clock.systemUTC(), MAX_CLAVES);
    }

    LimitadorPeticiones(Clock reloj, int maxClaves) {
        this.reloj = reloj;
        this.maxClaves = maxClaves;
    }

    /**
     * Cuenta una petición para la clave. Si ya se superó el máximo en la ventana, lanza
     * DemasiadasPeticiones con los segundos que faltan para poder reintentar.
     *
     * @param accion  nombre de la acción (separa los contadores de cada límite)
     * @param clave   quién (IP, correo, usuario)
     */
    public void verificar(String accion, String clave, int maximo, Duration ventana) {
        String k = accion + "|" + clave;
        long ahora = reloj.millis();
        long duracionMs = ventana.toMillis();
        if (!ventanas.containsKey(k) && ventanas.size() >= maxClaves) {
            hacerLugar(ahora);
        }
        boolean[] excedido = {false};
        long[] restanteMs = {0};
        ventanas.compute(k, (llave, previa) -> {
            if (previa == null || ahora - previa.inicioMs() >= duracionMs) {
                return new Ventana(ahora, 1);
            }
            if (previa.cuenta() >= maximo) {
                excedido[0] = true;
                restanteMs[0] = duracionMs - (ahora - previa.inicioMs());
                return previa;
            }
            return new Ventana(previa.inicioMs(), previa.cuenta() + 1);
        });
        if (excedido[0]) {
            long segundos = (restanteMs[0] + 999) / 1000;
            throw new DemasiadasPeticiones("Demasiados intentos. Inténtalo de nuevo en " + formatear(segundos), segundos);
        }
    }

    /** Borra las ventanas que ya vencieron (las más largas son de 1 hora). */
    @Scheduled(fixedDelay = 5 * 60 * 1000, initialDelay = 5 * 60 * 1000)
    public void limpiar() {
        long ahora = reloj.millis();
        ventanas.entrySet().removeIf(e -> ahora - e.getValue().inicioMs() >= Duration.ofHours(1).toMillis());
    }

    /** Si se llena, primero se borran las vencidas y, si no alcanza, el 10 % más antiguo. */
    private synchronized void hacerLugar(long ahora) {
        if (ventanas.size() < maxClaves) {
            return;
        }
        limpiar();
        if (ventanas.size() < maxClaves) {
            return;
        }
        int aBorrar = Math.max(1, maxClaves / 10);
        ventanas.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> e.getValue().inicioMs()))
                .limit(aBorrar)
                .map(Map.Entry::getKey)
                .toList()
                .forEach(ventanas::remove);
    }

    public int tamano() {
        return ventanas.size();
    }

    /** Solo para pruebas. */
    public void reiniciar() {
        ventanas.clear();
    }

    private static String formatear(long segundos) {
        if (segundos >= 120) {
            return (segundos + 59) / 60 + " minutos";
        }
        return segundos + " segundos";
    }
}
