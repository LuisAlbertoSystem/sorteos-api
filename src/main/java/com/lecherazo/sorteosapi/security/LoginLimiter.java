package com.lecherazo.sorteosapi.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Bloquea temporalmente un correo tras varios intentos de contraseña fallidos. */
@Component
public class LoginLimiter {

    static final int MAX_FALLOS = 5;
    static final Duration BLOQUEO = Duration.ofMinutes(15);

    private record Estado(int fallos, Instant bloqueadoHasta) {}

    private final Map<String, Estado> estados = new ConcurrentHashMap<>();

    public boolean bloqueado(String correo) {
        Estado e = estados.get(clave(correo));
        return e != null && e.bloqueadoHasta() != null && Instant.now().isBefore(e.bloqueadoHasta());
    }

    public void registrarFallo(String correo) {
        estados.compute(clave(correo), (k, previo) -> {
            int fallos = (previo == null ? 0 : previo.fallos()) + 1;
            if (fallos >= MAX_FALLOS) {
                return new Estado(0, Instant.now().plus(BLOQUEO));
            }
            return new Estado(fallos, null);
        });
    }

    public void registrarExito(String correo) {
        estados.remove(clave(correo));
    }

    private String clave(String correo) {
        return correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
    }
}
