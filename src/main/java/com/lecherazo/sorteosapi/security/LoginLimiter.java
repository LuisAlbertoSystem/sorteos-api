package com.lecherazo.sorteosapi.security;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bloquea temporalmente un correo tras varios intentos de contraseña fallidos.
 * Acotado en memoria: una limpieza programada borra lo vencido y hay un tope de correos.
 */
@Component
public class LoginLimiter {

    static final int MAX_FALLOS = 5;
    static final Duration BLOQUEO = Duration.ofMinutes(15);
    static final int MAX_CLAVES = 20_000;

    private record Estado(int fallos, Instant ultimoFallo, Instant bloqueadoHasta) {}

    private final Map<String, Estado> estados = new ConcurrentHashMap<>();

    public boolean bloqueado(String correo) {
        return segundosRestantes(correo) > 0;
    }

    /** Segundos que faltan para que se levante el bloqueo (0 si no está bloqueado). */
    public long segundosRestantes(String correo) {
        Estado e = estados.get(clave(correo));
        if (e == null || e.bloqueadoHasta() == null) {
            return 0;
        }
        long ms = Duration.between(Instant.now(), e.bloqueadoHasta()).toMillis();
        return ms <= 0 ? 0 : (ms + 999) / 1000;
    }

    public void registrarFallo(String correo) {
        String k = clave(correo);
        if (!estados.containsKey(k) && estados.size() >= MAX_CLAVES) {
            hacerLugar();
        }
        Instant ahora = Instant.now();
        estados.compute(k, (llave, previo) -> {
            int fallos = (previo == null ? 0 : previo.fallos()) + 1;
            if (fallos >= MAX_FALLOS) {
                return new Estado(0, ahora, ahora.plus(BLOQUEO));
            }
            return new Estado(fallos, ahora, null);
        });
    }

    public void registrarExito(String correo) {
        estados.remove(clave(correo));
    }

    /** Borra lo que ya no sirve: bloqueos vencidos y fallos sueltos de hace más de 15 minutos. */
    @Scheduled(fixedDelay = 5 * 60 * 1000, initialDelay = 5 * 60 * 1000)
    public void limpiar() {
        Instant ahora = Instant.now();
        estados.entrySet().removeIf(e -> {
            Estado s = e.getValue();
            if (s.bloqueadoHasta() != null) {
                return !ahora.isBefore(s.bloqueadoHasta());
            }
            return Duration.between(s.ultimoFallo(), ahora).compareTo(BLOQUEO) > 0;
        });
    }

    private synchronized void hacerLugar() {
        limpiar();
        if (estados.size() < MAX_CLAVES) {
            return;
        }
        estados.entrySet().stream()
                .sorted(Comparator.comparing(e -> e.getValue().ultimoFallo()))
                .limit(MAX_CLAVES / 10)
                .map(Map.Entry::getKey)
                .toList()
                .forEach(estados::remove);
    }

    int tamano() {
        return estados.size();
    }

    /** Solo para pruebas. */
    public void reiniciar() {
        estados.clear();
    }

    private String clave(String correo) {
        return correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
    }
}
