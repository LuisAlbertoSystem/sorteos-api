package com.lecherazo.sorteosapi.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/** Los 401 y 403 que genera Spring Security salen como JSON {@code {mensaje}}, nunca como HTML. */
@Component
public class RespuestasSeguridad {

    public AuthenticationEntryPoint sinSesion() {
        return (request, response, ex) ->
                escribir(response, HttpServletResponse.SC_UNAUTHORIZED, "Inicia sesión para continuar");
    }

    public AccessDeniedHandler sinPermiso() {
        return (request, response, ex) ->
                escribir(response, HttpServletResponse.SC_FORBIDDEN, "No tienes permiso para hacer esto");
    }

    private void escribir(HttpServletResponse response, int estado, String mensaje) throws java.io.IOException {
        response.setStatus(estado);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String json = "{\"mensaje\":\"" + mensaje.replace("\"", "\\\"") + "\"}";
        response.getWriter().write(json);
    }
}
