package com.lecherazo.sorteosapi.verificable;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Algoritmo de sorteo verificable {@code lecherazos-v1}. Clase pura (sin Spring ni red):
 * lo mismo se recalcula en el navegador y tiene que coincidir byte a byte.
 *
 * <ol>
 *   <li>{@code hashParticipantes = sha256hex("lecherazos-v1|participantes|" + sorteoId + "\n" + numeros.join("\n"))}.</li>
 *   <li>Faro drand quicknet: {@code roundAtOrAfter(t) = ceil((ceil(t_ms/1000) - genesis)/3) + 1}.</li>
 *   <li>Para {@code intento = 0,1,2...}: {@code x = HMAC-SHA256(clave = bytes del hex de la aleatoriedad,
 *       mensaje = "lecherazos-v1|id|hash|ronda|intento")} como entero sin signo big-endian de 256 bits.
 *       Se rechaza si {@code x >= 2^256 - (2^256 mod N)} (sin sesgo de módulo).</li>
 * </ol>
 */
public final class AlgoritmoLecherazos {

    public static final String NOMBRE = "lecherazos-v1";
    /** Varias posiciones (premios y suplentes) de una sola vez; ver {@link #derivarPosiciones}. */
    public static final String NOMBRE_V2 = "lecherazos-v2";
    public static final String CADENA_FARO = "52db9ba70e0cc0f6eaf7803dd07447a1f5477735fd3f661792ba94600c84e971";
    public static final long GENESIS_SEGUNDOS = 1692803367L;
    public static final long PERIODO_SEGUNDOS = 3L;

    private static final BigInteger DOS_256 = BigInteger.ONE.shiftLeft(256);
    private static final int MAX_INTENTOS = 1000;

    private AlgoritmoLecherazos() {
    }

    /** Resultado de derivar el ganador: cuántos intentos hicieron falta y el índice en la lista. */
    public record Resultado(int intentos, int indice) {
    }

    /** Texto canónico de la lista congelada de participantes. */
    public static String textoParticipantes(long sorteoId, List<Integer> numeros) {
        String lista = numeros.stream().map(String::valueOf).collect(Collectors.joining("\n"));
        return NOMBRE + "|participantes|" + sorteoId + "\n" + lista;
    }

    public static String hashParticipantes(long sorteoId, List<Integer> numeros) {
        return sha256Hex(textoParticipantes(sorteoId, numeros).getBytes(StandardCharsets.UTF_8));
    }

    /** Primera ronda del faro emitida en el instante dado o después. */
    public static long rondaDesdeInstante(Instant instante) {
        long milis = instante.toEpochMilli();
        long segundos = Math.floorDiv(milis, 1000L) + (Math.floorMod(milis, 1000L) == 0 ? 0 : 1);
        if (segundos <= GENESIS_SEGUNDOS) {
            return 1;
        }
        long delta = segundos - GENESIS_SEGUNDOS;
        long ciclos = (delta + PERIODO_SEGUNDOS - 1) / PERIODO_SEGUNDOS;
        return ciclos + 1;
    }

    /** Instante en que el faro emite una ronda. */
    public static Instant instanteDeRonda(long ronda) {
        return Instant.ofEpochSecond(GENESIS_SEGUNDOS + (ronda - 1) * PERIODO_SEGUNDOS);
    }

    /** La aleatoriedad del faro es sha256 de su firma. */
    public static String aleatoriedadDeFirma(String firmaHex) {
        return sha256Hex(HexFormat.of().parseHex(firmaHex));
    }

    public static Resultado derivarGanador(long sorteoId, String hashParticipantes, long ronda,
                                           String aleatoriedadHex, int cantidad) {
        if (cantidad < 1) {
            throw new IllegalArgumentException("No hay participantes para sortear");
        }
        byte[] clave = HexFormat.of().parseHex(aleatoriedadHex);
        BigInteger n = BigInteger.valueOf(cantidad);
        BigInteger limite = DOS_256.subtract(DOS_256.mod(n));
        for (int intento = 0; intento < MAX_INTENTOS; intento++) {
            String mensaje = NOMBRE + "|" + sorteoId + "|" + hashParticipantes + "|" + ronda + "|" + intento;
            BigInteger x = new BigInteger(1, hmacSha256(clave, mensaje.getBytes(StandardCharsets.UTF_8)));
            if (x.compareTo(limite) < 0) {
                return new Resultado(intento + 1, x.mod(n).intValueExact());
            }
        }
        throw new IllegalStateException("Rechazo excesivo: imposible en la práctica");
    }

    // ------------------------------------------------------------------ lecherazos-v2

    /** Una posición sorteada: el índice es dentro de la lista que QUEDABA en ese paso. */
    public record Posicion(int posicion, int indice, int numero, int intentos) {
    }

    /** Texto canónico v2: igual al v1, con el nombre del algoritmo nuevo (las huellas no se confunden). */
    public static String textoParticipantesV2(long sorteoId, List<Integer> numeros) {
        String lista = numeros.stream().map(String::valueOf).collect(Collectors.joining("\n"));
        return NOMBRE_V2 + "|participantes|" + sorteoId + "\n" + lista;
    }

    public static String hashParticipantesV2(long sorteoId, List<Integer> numeros) {
        return sha256Hex(textoParticipantesV2(sorteoId, numeros).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * {@code lecherazos-v2}: saca {@code posiciones} números distintos, en orden, de la lista
     * ascendente de vendidos. Para la posición {@code k = 1, 2, ...}: con los {@code N} que quedan,
     * {@code x = HMAC-SHA256(bytes(aleatoriedad), "lecherazos-v2|id|hash|ronda|k|intento")},
     * rechazo de módulo igual que v1, y el número {@code restantes[x mod N]} se retira antes del
     * siguiente paso. Las primeras posiciones son premios; las siguientes, suplentes.
     */
    public static List<Posicion> derivarPosiciones(long sorteoId, String hashParticipantes, long ronda,
                                                   String aleatoriedadHex, List<Integer> numeros, int posiciones) {
        if (numeros.isEmpty()) {
            throw new IllegalArgumentException("No hay participantes para sortear");
        }
        if (posiciones < 1 || posiciones > numeros.size()) {
            throw new IllegalArgumentException("Posiciones fuera de rango: " + posiciones + " de " + numeros.size());
        }
        byte[] clave = HexFormat.of().parseHex(aleatoriedadHex);
        List<Integer> restantes = new ArrayList<>(numeros);
        List<Posicion> salida = new ArrayList<>();
        for (int k = 1; k <= posiciones; k++) {
            BigInteger n = BigInteger.valueOf(restantes.size());
            BigInteger limite = DOS_256.subtract(DOS_256.mod(n));
            Posicion elegida = null;
            for (int intento = 0; intento < MAX_INTENTOS && elegida == null; intento++) {
                String mensaje = NOMBRE_V2 + "|" + sorteoId + "|" + hashParticipantes + "|" + ronda + "|" + k + "|" + intento;
                BigInteger x = new BigInteger(1, hmacSha256(clave, mensaje.getBytes(StandardCharsets.UTF_8)));
                if (x.compareTo(limite) < 0) {
                    int indice = x.mod(n).intValueExact();
                    elegida = new Posicion(k, indice, restantes.get(indice), intento + 1);
                }
            }
            if (elegida == null) {
                throw new IllegalStateException("Rechazo excesivo: imposible en la práctica");
            }
            restantes.remove(elegida.indice());
            salida.add(elegida);
        }
        return salida;
    }

    public static String sha256Hex(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] hmacSha256(byte[] clave, byte[] mensaje) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave, "HmacSHA256"));
            return mac.doFinal(mensaje);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
