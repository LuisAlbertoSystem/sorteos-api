package com.lecherazo.sorteosapi.verificable;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AlgoritmoLecherazosTest {

    private static final String ALEATORIEDAD = "9e8c1d6b4a2f0e3c5b7a9d1f2e4c6b8a0d2f4e6c8b1a3d5f7e9c0b2a4d6f8e1c";
    private static final List<Integer> NUMEROS = List.of(0, 3, 5, 8, 13, 21, 34, 55, 89, 144);

    @Test
    void vectorFijoCoincideConLaImplementacionDeReferencia() {
        String hash = AlgoritmoLecherazos.hashParticipantes(7, NUMEROS);
        assertEquals("914b37ec43e52cfdfcb569c31452f51175197609bd2e5e9e8faacaba958c7f1d", hash);

        var r = AlgoritmoLecherazos.derivarGanador(7, hash, 12345678L, ALEATORIEDAD, NUMEROS.size());
        assertEquals(1, r.intentos());
        assertEquals(5, r.indice());
        assertEquals(21, NUMEROS.get(r.indice()));

        System.out.println("VECTOR hashParticipantes=" + hash + " intentos=" + r.intentos()
                + " indiceGanador=" + r.indice() + " numeroGanador=" + NUMEROS.get(r.indice()));
    }

    @Test
    void vectorFijoV2CoincideConLaImplementacionDeReferencia() {
        // Calculado aparte con una implementación independiente (Python: hashlib + hmac)
        String hash = AlgoritmoLecherazos.hashParticipantesV2(7, NUMEROS);
        assertEquals("edefeb1cfb295265eac3001c98c617f591c11485c973f91a49d538f602998fe4", hash);

        var p = AlgoritmoLecherazos.derivarPosiciones(7, hash, 12345678L, ALEATORIEDAD, NUMEROS, 5);
        assertEquals(List.of(
                new AlgoritmoLecherazos.Posicion(1, 5, 21, 1),
                new AlgoritmoLecherazos.Posicion(2, 8, 144, 1),
                new AlgoritmoLecherazos.Posicion(3, 5, 34, 1),
                new AlgoritmoLecherazos.Posicion(4, 0, 0, 1),
                new AlgoritmoLecherazos.Posicion(5, 4, 55, 1)), p);
    }

    @Test
    void v2SacaNumerosDistintosYCubreATodos() {
        var p = AlgoritmoLecherazos.derivarPosiciones(7, "h", 1L, ALEATORIEDAD, NUMEROS, NUMEROS.size());
        assertEquals(NUMEROS.size(), p.stream().map(AlgoritmoLecherazos.Posicion::numero).distinct().count());
        // la primera posición de un paso más largo es la misma: los suplentes no cambian los premios
        var corto = AlgoritmoLecherazos.derivarPosiciones(7, "h", 1L, ALEATORIEDAD, NUMEROS, 2);
        assertEquals(corto, p.subList(0, 2));
        assertThrows(IllegalArgumentException.class,
                () -> AlgoritmoLecherazos.derivarPosiciones(7, "h", 1L, ALEATORIEDAD, NUMEROS, 11));
        assertThrows(IllegalArgumentException.class,
                () -> AlgoritmoLecherazos.derivarPosiciones(7, "h", 1L, ALEATORIEDAD, List.of(), 1));
    }

    @Test
    void v2EsUniformeEnLaPrimeraPosicion() {
        // 20 000 sorteos simulados con aleatoriedades distintas: cada número sale ~10 % primero
        int[] veces = new int[NUMEROS.size()];
        for (int i = 0; i < 20_000; i++) {
            String a = AlgoritmoLecherazos.sha256Hex(("semilla" + i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            veces[AlgoritmoLecherazos.derivarPosiciones(7, "h", i, a, NUMEROS, 1).get(0).indice()]++;
        }
        for (int v : veces) {
            assertTrue(v > 1_800 && v < 2_200, "frecuencia fuera de lo esperable: " + v);
        }
    }

    @Test
    void textoCanonicoSinSaltoFinal() {
        assertEquals("lecherazos-v1|participantes|7\n0\n3", AlgoritmoLecherazos.textoParticipantes(7, List.of(0, 3)));
    }

    @Test
    void rondaDelFaroSigueLaFormulaDelContrato() {
        // Antes o en el génesis: ronda 1
        assertEquals(1, AlgoritmoLecherazos.rondaDesdeInstante(Instant.ofEpochSecond(1692803367L)));
        assertEquals(1, AlgoritmoLecherazos.rondaDesdeInstante(Instant.ofEpochSecond(1000)));
        // un segundo después: ceil(1/3)+1 = 2
        assertEquals(2, AlgoritmoLecherazos.rondaDesdeInstante(Instant.ofEpochSecond(1692803368L)));
        assertEquals(2, AlgoritmoLecherazos.rondaDesdeInstante(Instant.ofEpochSecond(1692803370L)));
        assertEquals(3, AlgoritmoLecherazos.rondaDesdeInstante(Instant.ofEpochSecond(1692803371L)));
        // fracciones de segundo suben al segundo siguiente
        assertEquals(3, AlgoritmoLecherazos.rondaDesdeInstante(Instant.ofEpochMilli(1692803370001L)));
    }

    @Test
    void instanteDeRondaEsInversoDeLaRonda() {
        for (long ronda : new long[]{1, 2, 3, 1000, 12345678}) {
            Instant t = AlgoritmoLecherazos.instanteDeRonda(ronda);
            assertEquals(ronda, AlgoritmoLecherazos.rondaDesdeInstante(t));
        }
    }

    @Test
    void aleatoriedadEsSha256DeLaFirma() {
        // sha256 de los bytes 0x00 0x01
        assertEquals("b413f47d13ee2fe6c845b2ee141af81de858df4ec549a58b7970bb96645bc8d2",
                AlgoritmoLecherazos.aleatoriedadDeFirma("0001"));
    }

    @Test
    void conUnSoloParticipanteElIndiceEsCero() {
        var r = AlgoritmoLecherazos.derivarGanador(1, "h", 5, ALEATORIEDAD, 1);
        assertEquals(0, r.indice());
    }

    @Test
    void sinParticipantesFalla() {
        assertThrows(IllegalArgumentException.class,
                () -> AlgoritmoLecherazos.derivarGanador(1, "h", 5, ALEATORIEDAD, 0));
    }
}
