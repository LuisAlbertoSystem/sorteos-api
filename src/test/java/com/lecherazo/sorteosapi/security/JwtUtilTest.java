package com.lecherazo.sorteosapi.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {

    private JwtUtil con(String secreto) {
        JwtUtil u = new JwtUtil();
        ReflectionTestUtils.setField(u, "secret", secreto);
        ReflectionTestUtils.setField(u, "expiration", 60_000L);
        return u;
    }

    @Test
    void secretoCortoOVacioHaceFallarElArranqueConMensajeClaro() {
        for (String malo : new String[]{"", "corto", "a".repeat(31)}) {
            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> con(malo).validarSecreto());
            assertTrue(ex.getMessage().contains("JWT_SECRET"), ex.getMessage());
            assertTrue(ex.getMessage().contains("32"));
        }
        assertDoesNotThrow(() -> con("a".repeat(32)).validarSecreto());
    }

    @Test
    void elTokenLlevaLaVersionYSePuedeLeer() {
        JwtUtil u = con("b".repeat(64));
        u.validarSecreto();
        String token = u.generarToken("ana@test.com", "CLIENTE", 3);
        Claims c = u.leer(token).orElseThrow();
        assertEquals("ana@test.com", c.getSubject());
        assertEquals("CLIENTE", c.get("rol", String.class));
        assertEquals(3, JwtUtil.version(c));
        assertTrue(u.leer(token + "x").isEmpty());
        assertTrue(u.leer("basura").isEmpty());
    }
}
