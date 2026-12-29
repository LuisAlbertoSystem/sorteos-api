package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.model.Usuario;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Matriz de seguridad: qué ve el anónimo, el cliente y el administrador. */
class SeguridadTest extends BaseIntegracion {

    private void esperar(MockHttpServletRequestBuilder peticion, String token, int estado) throws Exception {
        if (token != null) {
            peticion.header("Authorization", token);
        }
        mvc.perform(peticion).andExpect(status().is(estado));
    }

    @Test
    void rutasPublicasFuncionanSinSesion() throws Exception {
        SorteoDTO s = sorteo(5, "10.00", 3);
        esperar(get("/api/test"), null, 200);
        esperar(get("/api/sorteos"), null, 200);
        esperar(get("/api/sorteos/" + s.getId()), null, 200);
        esperar(get("/api/sorteos/" + s.getId() + "/mapa"), null, 200);
        esperar(get("/api/sorteos/" + s.getId() + "/verificacion"), null, 200);
        esperar(get("/api/sorteos/" + s.getId() + "/tablero"), null, 200);
        esperar(get("/api/configuracion"), null, 200);
        esperar(get("/actuator/health"), null, 200);
    }

    @Test
    void rutasDeClienteExigenSesion() throws Exception {
        SorteoDTO s = sorteo(5, "10.00", 3);
        String[][] rutas = {
                {"GET", "/api/boletos/mis-boletos"},
                {"POST", "/api/boletos/comprar/" + s.getId()},
                {"POST", "/api/boletos/reportar-pago"},
                {"POST", "/api/boletos/comprobante"},
                {"POST", "/api/boletos/1/reportar-pago"},
                {"GET", "/api/cuenta"},
        };
        Usuario c = cliente("cliente@test.com");
        for (String[] r : rutas) {
            MockHttpServletRequestBuilder anonima = request(org.springframework.http.HttpMethod.valueOf(r[0]), r[1])
                    .contentType("application/json").content("{}");
            mvc.perform(anonima).andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith("application/json"))
                    .andExpect(jsonPath("$.mensaje").exists());
        }
        // Con sesión de cliente NO son 401 ni 403 (el cliente tiene acceso; la respuesta depende del contenido)
        for (String[] r : rutas) {
            int estado = mvc.perform(request(org.springframework.http.HttpMethod.valueOf(r[0]), r[1])
                            .header("Authorization", bearer(c)).contentType("application/json").content("{}"))
                    .andReturn().getResponse().getStatus();
            org.junit.jupiter.api.Assertions.assertTrue(estado != 401 && estado != 403,
                    r[0] + " " + r[1] + " respondió " + estado + " para un cliente");
        }
    }

    @Test
    void rutasDeAdministradorSonProhibidasParaClienteYAnonimo() throws Exception {
        SorteoDTO s = sorteo(5, "10.00", 3);
        Usuario c = cliente("cliente@test.com");
        String[][] rutas = {
                {"GET", "/api/boletos"},
                {"GET", "/api/boletos/pendientes-confirmar"},
                {"GET", "/api/boletos/sorteo/" + s.getId()},
                {"POST", "/api/boletos/1/confirmar-pago"},
                {"POST", "/api/boletos/1/liberar"},
                {"GET", "/api/usuarios"},
                {"DELETE", "/api/usuarios/1"},
                {"POST", "/api/sorteos"},
                {"PUT", "/api/sorteos/" + s.getId()},
                {"DELETE", "/api/sorteos/" + s.getId()},
                {"POST", "/api/sorteos/" + s.getId() + "/cerrar"},
                {"POST", "/api/sorteos/" + s.getId() + "/sortear"},
                {"POST", "/api/sorteos/" + s.getId() + "/finalizar"},
                {"POST", "/api/sorteos/" + s.getId() + "/cancelar"},
                {"PUT", "/api/configuracion"},
                {"GET", "/api/admin/estadisticas"},
                {"GET", "/api/admin/auditoria"},
                {"GET", "/api/admin/devoluciones"},
                {"GET", "/api/admin/reportes/ventas.csv"},
                {"POST", "/api/admin/pagos/confirmar"},
                {"POST", "/api/admin/pagos/liberar"},
                {"GET", "/api/admin/boletos/1/comprobante"},
        };
        for (String[] r : rutas) {
            var metodo = org.springframework.http.HttpMethod.valueOf(r[0]);
            mvc.perform(request(metodo, r[1]).contentType("application/json").content("{}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(request(metodo, r[1]).header("Authorization", bearer(c)).contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith("application/json"))
                    .andExpect(jsonPath("$.mensaje").exists());
        }
    }

    @Test
    void elAdministradorAccedeALasRutasDeAdmin() throws Exception {
        String t = tokenAdmin();
        for (String url : new String[]{"/api/boletos", "/api/usuarios", "/api/admin/estadisticas", "/api/admin/auditoria",
                "/api/admin/devoluciones", "/api/admin/reportes/ventas.csv", "/api/boletos/pendientes-confirmar"}) {
            mvc.perform(get(url).header("Authorization", t)).andExpect(status().isOk());
        }
    }

    @Test
    void tokenBasuraDaUnauthorizedEnJson() throws Exception {
        mvc.perform(get("/api/cuenta").header("Authorization", "Bearer esto.no.es.un.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(containsString("mensaje")));
    }

    @Test
    void usuarioEliminadoConTokenValidoNoReventaYQuedaSinAutenticar() throws Exception {
        Usuario c = cliente("fantasma@test.com");
        String token = bearer(c);
        usuarios.deleteById(c.getId());
        mvc.perform(get("/api/cuenta").header("Authorization", token)).andExpect(status().isUnauthorized());
        // en una ruta pública no pasa nada
        mvc.perform(get("/api/sorteos").header("Authorization", token)).andExpect(status().isOk());
    }

    @Test
    void imagenesSubidasNoExponenComprobantes() throws Exception {
        // la carpeta privada de comprobantes no está mapeada a ninguna ruta pública
        mvc.perform(get("/uploads/../comprobantes/x.png")).andExpect(status().is4xxClientError());
    }
}
