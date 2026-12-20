package com.lecherazo.sorteosapi.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LoginLimiterTest {

    @Test
    void bloqueaTrasVariosFallosYNoDistingueMayusculas() {
        LoginLimiter limiter = new LoginLimiter();
        for (int i = 0; i < LoginLimiter.MAX_FALLOS - 1; i++) {
            limiter.registrarFallo("Ana@Correo.com");
        }
        assertFalse(limiter.bloqueado("ana@correo.com"));

        limiter.registrarFallo("ana@correo.com");
        assertTrue(limiter.bloqueado("ANA@correo.com"));
    }

    @Test
    void unLoginExitosoLimpiaLosFallos() {
        LoginLimiter limiter = new LoginLimiter();
        for (int i = 0; i < LoginLimiter.MAX_FALLOS - 1; i++) {
            limiter.registrarFallo("x@x.com");
        }
        limiter.registrarExito("x@x.com");
        limiter.registrarFallo("x@x.com");
        assertFalse(limiter.bloqueado("x@x.com"));
    }
}
