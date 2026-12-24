package com.lecherazo.sorteosapi.security;

import com.lecherazo.sorteosapi.exception.DemasiadasPeticiones;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class LimitadorPeticionesTest {

    /** Reloj que avanza a mano. */
    static class RelojManual extends Clock {
        Instant ahora = Instant.parse("2026-01-01T00:00:00Z");
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return ahora; }
        void avanzar(Duration d) { ahora = ahora.plus(d); }
    }

    @Test
    void permiteHastaElMaximoYLuegoDaRetryAfter() {
        RelojManual reloj = new RelojManual();
        LimitadorPeticiones l = new LimitadorPeticiones(reloj, 100);
        for (int i = 0; i < 3; i++) {
            l.verificar("a", "ip1", 3, Duration.ofHours(1));
        }
        reloj.avanzar(Duration.ofMinutes(10));
        DemasiadasPeticiones ex = assertThrows(DemasiadasPeticiones.class, () -> l.verificar("a", "ip1", 3, Duration.ofHours(1)));
        assertEquals(50 * 60, ex.getReintentarEnSegundos());
        // otra clave u otra acción no se ven afectadas
        l.verificar("a", "ip2", 3, Duration.ofHours(1));
        l.verificar("b", "ip1", 3, Duration.ofHours(1));
    }

    @Test
    void laVentanaSeReiniciaAlVencer() {
        RelojManual reloj = new RelojManual();
        LimitadorPeticiones l = new LimitadorPeticiones(reloj, 100);
        l.verificar("a", "x", 1, Duration.ofMinutes(10));
        assertThrows(DemasiadasPeticiones.class, () -> l.verificar("a", "x", 1, Duration.ofMinutes(10)));
        reloj.avanzar(Duration.ofMinutes(10));
        l.verificar("a", "x", 1, Duration.ofMinutes(10));
    }

    @Test
    void laMemoriaEstaAcotada() {
        RelojManual reloj = new RelojManual();
        LimitadorPeticiones l = new LimitadorPeticiones(reloj, 50);
        for (int i = 0; i < 500; i++) {
            l.verificar("a", "ip" + i, 5, Duration.ofHours(1));
            reloj.avanzar(Duration.ofMillis(10));
        }
        assertTrue(l.tamano() <= 50, "tamaño " + l.tamano());
    }

    @Test
    void laLimpiezaBorraLasVentanasVencidas() {
        RelojManual reloj = new RelojManual();
        LimitadorPeticiones l = new LimitadorPeticiones(reloj, 100);
        for (int i = 0; i < 10; i++) {
            l.verificar("a", "ip" + i, 5, Duration.ofMinutes(5));
        }
        reloj.avanzar(Duration.ofHours(2));
        l.limpiar();
        assertEquals(0, l.tamano());
    }
}
