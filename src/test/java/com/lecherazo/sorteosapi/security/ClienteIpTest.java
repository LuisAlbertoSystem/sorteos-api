package com.lecherazo.sorteosapi.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClienteIpTest {

    private MockHttpServletRequest peticion(String remota, String reenviada) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.setRemoteAddr(remota);
        if (reenviada != null) r.addHeader("X-Forwarded-For", reenviada);
        return r;
    }

    @Test
    void detrasDeNginxUsaLaIpQueEseNginxAnadio() {
        assertEquals("203.0.113.7", ClienteIp.de(peticion("172.18.0.4", "203.0.113.7")));
        // un cliente que intenta falsear la cabecera: nginx añade su IP real al final
        assertEquals("203.0.113.7", ClienteIp.de(peticion("172.18.0.4", "1.2.3.4, 203.0.113.7")));
    }

    @Test
    void conexionDirectaDesdeInternetIgnoraLaCabecera() {
        assertEquals("198.51.100.20", ClienteIp.de(peticion("198.51.100.20", "1.2.3.4")));
    }

    @Test
    void sinCabeceraUsaLaConexion() {
        assertEquals("127.0.0.1", ClienteIp.de(peticion("127.0.0.1", null)));
    }
}
