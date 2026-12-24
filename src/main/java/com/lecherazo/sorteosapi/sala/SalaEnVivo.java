package com.lecherazo.sorteosapi.sala;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Presencia y reacciones de la sala, solo en memoria y acotadas: no se guardan en la base ni
 * identifican a nadie (el visitante es un número al azar que genera el navegador).
 */
@Component
public class SalaEnVivo {

    /** Tipos de reacción permitidos: no se acepta texto libre. */
    public static final Set<String> TIPOS = Set.of("aplauso", "fuego", "corazon", "sorpresa", "suerte");

    static final long PRESENCIA_MS = 20_000;
    static final long REACCION_MS = 8_000;
    static final int MAX_SALAS = 500;
    static final int MAX_VISITANTES = 5_000;
    static final int MAX_REACCIONES = 40;

    public record Reaccion(long id, String tipo) {
    }

    private record Marca(long id, String tipo, long ms) {
    }

    private final Map<Long, Map<String, Long>> presencia = new ConcurrentHashMap<>();
    private final Map<Long, Deque<Marca>> reacciones = new ConcurrentHashMap<>();
    private final AtomicLong secuencia = new AtomicLong();
    private final Clock reloj;

    public SalaEnVivo(Clock reloj) {
        this.reloj = reloj;
    }

    /** Marca al visitante como presente y devuelve cuántos hay en la sala. */
    public int latido(long sorteoId, String visitante) {
        long ahora = reloj.millis();
        if (!presencia.containsKey(sorteoId) && presencia.size() >= MAX_SALAS) {
            limpiar(ahora);
        }
        Map<String, Long> sala = presencia.computeIfAbsent(sorteoId, k -> new ConcurrentHashMap<>());
        sala.values().removeIf(ms -> ahora - ms > PRESENCIA_MS);
        if (visitante != null && (sala.containsKey(visitante) || sala.size() < MAX_VISITANTES)) {
            sala.put(visitante, ahora);
        }
        return sala.size();
    }

    public void reaccionar(long sorteoId, String tipo) {
        if (!TIPOS.contains(tipo)) {
            throw new IllegalArgumentException("Reacción no permitida");
        }
        long ahora = reloj.millis();
        if (!reacciones.containsKey(sorteoId) && reacciones.size() >= MAX_SALAS) {
            limpiar(ahora);
        }
        Deque<Marca> cola = reacciones.computeIfAbsent(sorteoId, k -> new ArrayDeque<>());
        synchronized (cola) {
            cola.addLast(new Marca(secuencia.incrementAndGet(), tipo, ahora));
            while (cola.size() > MAX_REACCIONES) {
                cola.removeFirst();
            }
        }
    }

    /** Las reacciones de los últimos segundos; el navegador anima solo las que no vio. */
    public List<Reaccion> recientes(long sorteoId) {
        Deque<Marca> cola = reacciones.get(sorteoId);
        if (cola == null) {
            return List.of();
        }
        long ahora = reloj.millis();
        synchronized (cola) {
            cola.removeIf(m -> ahora - m.ms() > REACCION_MS);
            return cola.stream().map(m -> new Reaccion(m.id(), m.tipo())).toList();
        }
    }

    private void limpiar(long ahora) {
        presencia.values().forEach(sala -> sala.values().removeIf(ms -> ahora - ms > PRESENCIA_MS));
        presencia.values().removeIf(Map::isEmpty);
        reacciones.values().forEach(cola -> {
            synchronized (cola) {
                cola.removeIf(m -> ahora - m.ms() > REACCION_MS);
            }
        });
        reacciones.values().removeIf(Deque::isEmpty);
        // Si aun así no hay lugar, se vacía todo: es información efímera
        if (presencia.size() >= MAX_SALAS) {
            presencia.clear();
        }
        if (reacciones.size() >= MAX_SALAS) {
            reacciones.clear();
        }
    }

    /** Solo para pruebas. */
    public void reiniciar() {
        presencia.clear();
        reacciones.clear();
    }
}
