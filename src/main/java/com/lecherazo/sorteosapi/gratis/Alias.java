package com.lecherazo.sorteosapi.gratis;

import com.lecherazo.sorteosapi.exception.ReglaNegocio;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * El alias se muestra en una transmisión en vivo: corto, sin símbolos raros y sin groserías ni
 * suplantaciones evidentes. No es un filtro perfecto; el anfitrión puede ocultar un nombre.
 */
public final class Alias {

    public static final int MAX = 18;
    private static final Pattern VALIDO = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} ._-]{1," + (MAX - 1) + "}");
    /** Se buscan dentro del texto (sin tildes ni números que imitan letras). */
    private static final List<String> PROHIBIDAS = List.of("puta", "puto", "mierda", "verga", "pinga", "chucha", "concha",
            "cojud", "huevon", "cabron", "maricon", "pendej", "joder", "carajo", "conchatu", "porno", "sexo",
            "nazi", "hitler", "imbecil", "estupid", "idiota", "violad", "vagina", "malparid", "gonorrea", "fuck", "shit", "bitch", "admin", "lecherazo", "moderador",
            "soporte", "xeno", "ganador", "oficial");
    /** Solo como palabra completa: cortas, darían falsos positivos dentro de otras. */
    private static final List<String> PROHIBIDAS_EXACTAS = List.of("csm", "ctm", "ptm", "hdp", "culo", "mrd", "qlo",
            "pene", "teta", "orto", "perra", "zorra", "marica", "mongol");

    private Alias() {
    }

    /** Devuelve el alias limpio o lanza ReglaNegocio con un mensaje para la persona. */
    public static String validar(String crudo) {
        String a = crudo == null ? "" : crudo.strip().replaceAll("\\s+", " ");
        if (a.length() < 2) {
            throw new ReglaNegocio("Escribe un alias de al menos 2 letras");
        }
        if (a.length() > MAX) {
            throw new ReglaNegocio("El alias puede tener hasta " + MAX + " caracteres");
        }
        if (!VALIDO.matcher(a).matches()) {
            throw new ReglaNegocio("Usa solo letras, números, espacios, punto, guion o guion bajo");
        }
        String plano = plano(a);
        String junto = plano.replaceAll("[ ._-]", "");
        for (String p : PROHIBIDAS) {
            if (junto.contains(plano(p))) {
                throw new ReglaNegocio("Ese alias no está permitido. Prueba con otro");
            }
        }
        for (String palabra : plano.split("[ ._-]+")) {
            if (PROHIBIDAS_EXACTAS.stream().map(Alias::plano).anyMatch(palabra::equals)) {
                throw new ReglaNegocio("Ese alias no está permitido. Prueba con otro");
            }
        }
        return a;
    }

    static String plano(String s) {
        String sinTildes = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('4', 'a')
                .replace('5', 's').replace('7', 't').replace('@', 'a').replaceAll("(.)\\1+", "$1");
    }
}
