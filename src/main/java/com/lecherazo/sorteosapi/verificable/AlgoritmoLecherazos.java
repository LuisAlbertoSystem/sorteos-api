package com.lecherazo.sorteosapi.verificable;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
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
