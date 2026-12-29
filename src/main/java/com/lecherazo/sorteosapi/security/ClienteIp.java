package com.lecherazo.sorteosapi.security;

import jakarta.servlet.http.HttpServletRequest;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * IP real de quien hace la petición. La API vive detrás de nginx: si la conexión directa viene de
 * una red privada o local (el propio nginx), se confía en el último valor de X-Forwarded-For, que es
 * el que añadió ese nginx. Si la conexión viene de internet, se ignora la cabecera (la podría falsear).
 */
public final class ClienteIp {

    private ClienteIp() {
    }

    public static String de(HttpServletRequest request) {
        String remota = request.getRemoteAddr();
        String reenviada = request.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank() && esRedConfiable(remota)) {
            String[] partes = reenviada.split(",");
            String ultima = partes[partes.length - 1].trim();
            if (!ultima.isEmpty() && ultima.length() <= 64) {
                return ultima;
            }
        }
        return remota == null ? "desconocida" : remota;
    }

    static boolean esRedConfiable(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        try {
            InetAddress a = InetAddress.getByName(ip);
            return a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
