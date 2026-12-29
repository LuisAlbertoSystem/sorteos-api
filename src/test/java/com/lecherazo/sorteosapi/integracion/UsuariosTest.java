package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.model.Usuario;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UsuariosTest extends BaseIntegracion {

    private static String registro(String correo, boolean acepta) {
        return "{\"nombre\":\"Luis Gómez\",\"correo\":\"" + correo + "\",\"password\":\"secreta123\",\"aceptaTerminos\":" + acepta + "}";
    }

    @Test
    void registroExigeTerminosYNormalizaElCorreo() throws Exception {
        mvc.perform(postJson("/api/usuarios", null, registro("luis@test.com", false)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Debes aceptar las bases y confirmar que eres mayor de 18 años"));
        mvc.perform(postJson("/api/usuarios", null, "{\"nombre\":\"Luis\",\"correo\":\"luis@test.com\",\"password\":\"secreta123\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(postJson("/api/usuarios", null, registro("  Luis@Test.COM ", true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.correo").value("luis@test.com"))
                .andExpect(jsonPath("$.rol").value("CLIENTE"))
                .andExpect(jsonPath("$.password").doesNotExist());
        assertNotNull(jdbc.queryForObject("SELECT terminos_aceptados_en FROM usuarios WHERE correo = 'luis@test.com'", java.sql.Timestamp.class));

        // el mismo correo con otras mayúsculas: 409
        mvc.perform(postJson("/api/usuarios", null, registro("LUIS@test.com", true))).andExpect(status().isConflict());
        // validación de formato
        mvc.perform(postJson("/api/usuarios", null, registro("no-es-correo", true)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.correo").exists());
    }

    @Test
    void loginIgnoraMayusculasYDevuelveElNombre() throws Exception {
        mvc.perform(postJson("/api/usuarios", null, registro("luis@test.com", true))).andExpect(status().isCreated());
        mvc.perform(postJson("/api/login", null, "{\"correo\":\"LUIS@Test.com\",\"password\":\"secreta123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.correo").value("luis@test.com"))
                .andExpect(jsonPath("$.rol").value("CLIENTE"))
                .andExpect(jsonPath("$.nombre").value("Luis Gómez"));
        mvc.perform(postJson("/api/login", null, "{\"correo\":\"luis@test.com\",\"password\":\"mala\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.mensaje").value("Correo o contraseña incorrectos"));
        mvc.perform(postJson("/api/login", null, "{\"correo\":\"nadie@test.com\",\"password\":\"mala\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(postJson("/api/login", null, "{}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/login").contentType("application/json").content("{no es json"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").exists());
    }

    @Test
    void cincoFallosBloqueanElCorreoCon429() throws Exception {
        cliente("bloqueado@test.com");
        for (int i = 0; i < 5; i++) {
            mvc.perform(postJson("/api/login", null, "{\"correo\":\"bloqueado@test.com\",\"password\":\"mala\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(postJson("/api/login", null, "{\"correo\":\"bloqueado@test.com\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
    }

    @Test
    void loginTieneLimitePorIp() throws Exception {
        for (int i = 0; i < 30; i++) {
            mvc.perform(postJson("/api/login", null, "{\"correo\":\"x" + i + "@test.com\",\"password\":\"mala\"}"));
        }
        mvc.perform(postJson("/api/login", null, "{\"correo\":\"otro@test.com\",\"password\":\"mala\"}"))
                .andExpect(status().isTooManyRequests());
        // otra IP real (detrás de nginx) no se ve afectada
        mvc.perform(postJson("/api/login", null, "{\"correo\":\"otro@test.com\",\"password\":\"mala\"}")
                        .with(r -> { r.setRemoteAddr("172.18.0.5"); return r; }).header("X-Forwarded-For", "203.0.113.9"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registroTieneLimitePorIp() throws Exception {
        for (int i = 0; i < 10; i++) {
            mvc.perform(postJson("/api/usuarios", null, registro("u" + i + "@test.com", true))).andExpect(status().isCreated());
        }
        mvc.perform(postJson("/api/usuarios", null, registro("u11@test.com", true))).andExpect(status().isTooManyRequests());
    }

    @Test
    void cambiarPasswordInvalidaLosTokensAnteriores() throws Exception {
        Usuario c = cliente("cambia@test.com");
        String viejo = bearer(c);
        mvc.perform(get("/api/cuenta").header("Authorization", viejo)).andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value("cambia@test.com"));

        mvc.perform(put("/api/cuenta/password").header("Authorization", viejo).contentType("application/json")
                        .content("{\"passwordActual\":\"" + PASSWORD + "\",\"passwordNueva\":\"nuevaclave1\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/cuenta").header("Authorization", viejo)).andExpect(status().isUnauthorized());
        // con la contraseña nueva, el login da un token que sí vale
        MvcResult login = mvc.perform(postJson("/api/login", null, "{\"correo\":\"cambia@test.com\",\"password\":\"nuevaclave1\"}"))
                .andExpect(status().isOk()).andReturn();
        String nuevo = "Bearer " + json(login, "$.token");
        mvc.perform(get("/api/cuenta").header("Authorization", nuevo)).andExpect(status().isOk());
        // contraseña actual incorrecta
        mvc.perform(put("/api/cuenta/password").header("Authorization", nuevo).contentType("application/json")
                        .content("{\"passwordActual\":\"incorrecta\",\"passwordNueva\":\"otraclave12\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void recuperarContrasenaInvalidaTokensYTieneLimites() throws Exception {
        Usuario c = cliente("olvido@test.com");
        String viejo = bearer(c);

        mvc.perform(postJson("/api/solicitar-recuperacion", null, "{\"correo\":\"OLVIDO@test.com\"}")).andExpect(status().isOk());
        String codigo = jdbc.queryForObject("SELECT codigo_recuperacion FROM usuarios WHERE correo = 'olvido@test.com'", String.class);
        assertNotNull(codigo);
        // si el correo no existe responde igual
        mvc.perform(postJson("/api/solicitar-recuperacion", null, "{\"correo\":\"nadie@test.com\"}")).andExpect(status().isOk());

        // código equivocado
        String malo = codigo.equals("000000") ? "111111" : "000000";
        mvc.perform(postJson("/api/confirmar-recuperacion", null,
                        "{\"correo\":\"olvido@test.com\",\"codigo\":\"" + malo + "\",\"nuevaPassword\":\"clavenueva1\"}"))
                .andExpect(status().isBadRequest());
        assertEquals(1, jdbc.queryForObject("SELECT intentos_recuperacion FROM usuarios WHERE correo = 'olvido@test.com'", Integer.class),
                "el intento fallido se guarda aunque se lance el error");
        mvc.perform(postJson("/api/confirmar-recuperacion", null,
                        "{\"correo\":\"olvido@test.com\",\"codigo\":\"" + codigo + "\",\"nuevaPassword\":\"clavenueva1\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cuenta").header("Authorization", viejo)).andExpect(status().isUnauthorized());

        // límite: 3 solicitudes por hora y por correo (ya hicimos 1 para este correo)
        mvc.perform(postJson("/api/solicitar-recuperacion", null, "{\"correo\":\"olvido@test.com\"}")).andExpect(status().isOk());
        mvc.perform(postJson("/api/solicitar-recuperacion", null, "{\"correo\":\"Olvido@test.com\"}")).andExpect(status().isOk());
        mvc.perform(postJson("/api/solicitar-recuperacion", null, "{\"correo\":\"olvido@test.com\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
    }

    @Test
    void solicitarRecuperacionTieneLimitePorIp() throws Exception {
        for (int i = 0; i < 20; i++) {
            mvc.perform(postJson("/api/solicitar-recuperacion", null, "{\"correo\":\"a" + i + "@test.com\"}")).andExpect(status().isOk());
        }
        mvc.perform(postJson("/api/solicitar-recuperacion", null, "{\"correo\":\"a99@test.com\"}")).andExpect(status().isTooManyRequests());
    }

    @Test
    void cuentaSeEditaYElAdminNoRepiteCorreos() throws Exception {
        Usuario a = cliente("a@test.com");
        Usuario b = cliente("b@test.com");
        mvc.perform(put("/api/cuenta").header("Authorization", bearer(a)).contentType("application/json")
                        .content("{\"nombre\":\"Nuevo Nombre\",\"telefono\":\"987654321\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Nuevo Nombre"))
                .andExpect(jsonPath("$.telefono").value("987654321"));
        mvc.perform(put("/api/cuenta").header("Authorization", bearer(a)).contentType("application/json").content("{\"nombre\":\"\"}"))
                .andExpect(status().isBadRequest());

        // el administrador no puede ponerle a b el correo de a (aunque cambien las mayúsculas)
        mvc.perform(put("/api/usuarios/" + b.getId()).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"nombre\":\"B\",\"correo\":\"A@Test.com\"}"))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/usuarios/" + b.getId()).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"nombre\":\"B\",\"correo\":\"B2@Test.com\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.correo").value("b2@test.com"));
        mvc.perform(put("/api/usuarios/99999").header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"nombre\":\"B\",\"correo\":\"zz@test.com\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/usuarios/" + a.getId()).header("Authorization", tokenAdmin())).andExpect(status().isNoContent());
    }

    @Test
    void erroresInesperadosNoFiltranDetalles() throws Exception {
        // ruta inexistente: JSON con mensaje
        mvc.perform(get("/api/no-existe").header("Authorization", tokenAdmin()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.mensaje").exists());
        // método no permitido
        mvc.perform(delete("/api/sorteos").header("Authorization", tokenAdmin()))
                .andExpect(status().is(405)).andExpect(jsonPath("$.mensaje").exists());
    }
}
