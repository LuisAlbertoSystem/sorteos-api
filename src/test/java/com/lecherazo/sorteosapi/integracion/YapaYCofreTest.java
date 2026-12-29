package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.verificable.AlgoritmoLecherazos;
import com.lecherazo.sorteosapi.verificable.TareaSorteoAutomatico;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * La Yapa (posiciones extra del mismo sorteo, reveladas al final), el cofre (un premio por puesto)
 * y el muro público de ganadores.
 */
class YapaYCofreTest extends BaseIntegracion {

    @Autowired TareaSorteoAutomatico tarea;

    private long crearSala(String extra) throws Exception {
        String cuerpo = "{\"titulo\":\"Cofre navideño\",\"premio\":\"Canasta\",\"totalNumeros\":100,\"precioPorNumero\":0,"
                + "\"maxPorPersona\":1,\"acceso\":\"GRATIS\",\"modalidad\":\"LLUVIA\",\"cantidadGanadores\":2,\"suplentes\":1" + extra + "}";
        MvcResult r = mvc.perform(postJson("/api/sorteos", tokenAdmin(), cuerpo)).andExpect(status().isCreated()).andReturn();
        return ((Number) json(r, "$.id")).longValue();
    }

    private void entran(long id, int cuantos) throws Exception {
        for (int i = 1; i <= cuantos; i++) {
            String cuerpo = "{\"alias\":\"Persona " + i + "\",\"dispositivo\":\"disp-yapa-" + String.format("%06d", i) + "\"}";
            mvc.perform(postJson("/api/sorteos/" + id + "/unirse", null, cuerpo)).andExpect(status().isOk());
        }
    }

    private void sortear(long id) {
        sorteoService.cerrar(id, "admin@test.com");
        long pasada = AlgoritmoLecherazos.rondaDesdeInstante(Instant.now().minusSeconds(120));
        jdbc.update("UPDATE sorteos SET ronda_faro = ? WHERE id = ?", pasada, id);
        assertEquals(1, tarea.sortearPendientes());
    }

    @Test
    void laYapaSaleDelMismoSorteoQuedaOcultaYSeCompruebaAlRevelarla() throws Exception {
        limitador.limpiar();
        long id = crearSala(",\"yapas\":1,\"premioYapa\":\"Taza de XENO\",\"premiosPuestos\":[\"AirPods\",\"Parlante\"]");
        entran(id, 8);
        // un invitado con sesión (entra antes del cierre) para probar los permisos
        String invitado = "Bearer " + json(mvc.perform(postJson("/api/sorteos/" + id + "/unirse", null,
                "{\"alias\":\"Curioso\",\"dispositivo\":\"disp-yapa-curioso1\"}")).andReturn(), "$.token");

        // antes del resultado no se puede revelar
        mvc.perform(postJson("/api/sorteos/" + id + "/yapa", tokenAdmin(), "{}")).andExpect(status().isConflict());

        sortear(id);
        salaService.olvidar(id);

        // la sala muestra premios y suplente, el cofre y que hay Yapa, pero no quién salió en ella
        mvc.perform(get("/api/sorteos/" + id + "/sala"))
                .andExpect(jsonPath("$.resultados", hasSize(3)))
                .andExpect(jsonPath("$.premiosPuestos", contains("AirPods", "Parlante")))
                .andExpect(jsonPath("$.yapas").value(1))
                .andExpect(jsonPath("$.premioYapa").value("Taza de XENO"))
                .andExpect(jsonPath("$.yapaRevelada").value(false))
                .andExpect(jsonPath("$.yapa", hasSize(0)));
        mvc.perform(get("/api/sorteos/" + id + "/verificacion")).andExpect(jsonPath("$.posiciones", hasSize(3)));

        // solo el administrador revela
        mvc.perform(postJson("/api/sorteos/" + id + "/yapa", invitado, "{}")).andExpect(status().isForbidden());
        mvc.perform(postJson("/api/sorteos/" + id + "/yapa", null, "{}")).andExpect(status().isUnauthorized());

        mvc.perform(postJson("/api/sorteos/" + id + "/yapa", tokenAdmin(), "{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.yapaRevelada").value(true));
        // revelar dos veces no cambia nada
        mvc.perform(postJson("/api/sorteos/" + id + "/yapa", tokenAdmin(), "{}")).andExpect(status().isOk());

        MvcResult sala = mvc.perform(get("/api/sorteos/" + id + "/sala"))
                .andExpect(jsonPath("$.yapaRevelada").value(true))
                .andExpect(jsonPath("$.yapa", hasSize(1)))
                .andExpect(jsonPath("$.yapa[0].posicion").value(4)).andReturn();
        List<Map<String, Object>> resultados = json(sala, "$.resultados");
        Set<Object> yaSalieron = new HashSet<>();
        resultados.forEach(r -> yaSalieron.add(r.get("numero")));
        Object numeroYapa = json(sala, "$.yapa[0].numero");
        assertFalse(yaSalieron.contains(numeroYapa), "La Yapa es solo entre quienes no salieron");

        // la verificación ahora incluye la Yapa y coincide con el algoritmo de siempre
        MvcResult v = mvc.perform(get("/api/sorteos/" + id + "/verificacion"))
                .andExpect(jsonPath("$.posiciones", hasSize(4))).andReturn();
        long ronda = ((Number) json(v, "$.rondaFaro")).longValue();
        String aleatoriedad = json(v, "$.aleatoriedad");
        String hash = json(v, "$.hashParticipantes");
        List<Integer> publicados = json(v, "$.numeros");
        var esperado = AlgoritmoLecherazos.derivarPosiciones(id, hash, ronda, aleatoriedad, publicados, 4);
        List<Map<String, Object>> posiciones = json(v, "$.posiciones");
        for (int i = 0; i < 4; i++) {
            assertEquals(esperado.get(i).numero(), ((Number) posiciones.get(i).get("numero")).intValue());
        }

        // el muro de ganadores es público y no expone correos
        MvcResult muro = mvc.perform(get("/api/ganadores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sorteoId").value(id))
                .andExpect(jsonPath("$[0].ganadores", hasSize(2)))
                .andExpect(jsonPath("$[0].yapa", hasSize(1)))
                .andExpect(jsonPath("$[0].premioYapa").value("Taza de XENO"))
                .andExpect(jsonPath("$[0].verificable").value(true)).andReturn();
        assertFalse(muro.getResponse().getContentAsString().contains("@"));
    }

    @Test
    void sinYapaTodoQuedaComoAntes() throws Exception {
        limitador.limpiar();
        long id = crearSala("");
        entran(id, 5);
        sortear(id);
        salaService.olvidar(id);
        mvc.perform(get("/api/sorteos/" + id + "/sala"))
                .andExpect(jsonPath("$.resultados", hasSize(3)))
                .andExpect(jsonPath("$.yapas").value(0))
                .andExpect(jsonPath("$.yapa", hasSize(0)))
                .andExpect(jsonPath("$.premiosPuestos", hasSize(0)));
        mvc.perform(get("/api/sorteos/" + id + "/verificacion")).andExpect(jsonPath("$.posiciones", hasSize(3)));
        mvc.perform(postJson("/api/sorteos/" + id + "/yapa", tokenAdmin(), "{}")).andExpect(status().isConflict());
    }

    @Test
    void duplicarCopiaLaYapaYElCofreYElClasicoNoTieneYapa() throws Exception {
        long id = crearSala(",\"yapas\":2,\"premioYapa\":\"Gorro\",\"premiosPuestos\":[\"Uno\",\"Dos\",\"\"]");
        MvcResult d = mvc.perform(conToken(post("/api/sorteos/" + id + "/duplicar"), tokenAdmin()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.yapas").value(2))
                .andExpect(jsonPath("$.premioYapa").value("Gorro"))
                .andExpect(jsonPath("$.premiosPuestos", contains("Uno", "Dos"))).andReturn();
        assertNotEquals(id, ((Number) json(d, "$.id")).longValue());

        String clasico = "{\"titulo\":\"Clásico\",\"totalNumeros\":50,\"precioPorNumero\":2,\"maxPorPersona\":5,"
                + "\"modalidad\":\"CLASICO\",\"yapas\":2}";
        mvc.perform(postJson("/api/sorteos", tokenAdmin(), clasico))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.yapas").value(0));

        mvc.perform(postJson("/api/sorteos", tokenAdmin(),
                        "{\"titulo\":\"Mucha yapa\",\"totalNumeros\":50,\"precioPorNumero\":0,\"acceso\":\"GRATIS\",\"modalidad\":\"LLUVIA\",\"yapas\":4}"))
                .andExpect(status().isBadRequest());
    }
}
