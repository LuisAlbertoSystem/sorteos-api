package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.verificable.AlgoritmoLecherazos;
import com.lecherazo.sorteosapi.verificable.TareaSorteoAutomatico;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Modalidad «Lluvia de nombres»: varios premios y suplentes de un mismo sorteo verificable. */
class LluviaDeNombresTest extends BaseIntegracion {

    @Autowired TareaSorteoAutomatico tarea;

    private void vender(Usuario u, long sorteoId, int n, String codigo) throws Exception {
        List<Integer> ids = comprar(u, sorteoId, n);
        mvc.perform(postJson("/api/boletos/reportar-pago", bearer(u), "{\"boletoIds\":" + ids + ",\"codigoPago\":\"" + codigo + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(postJson("/api/admin/pagos/confirmar", tokenAdmin(), "{\"boletoIds\":" + ids + "}")).andExpect(status().isOk());
    }

    private void hacerQueLaRondaYaSeEmitio(long sorteoId) {
        long pasada = AlgoritmoLecherazos.rondaDesdeInstante(Instant.now().minusSeconds(120));
        jdbc.update("UPDATE sorteos SET ronda_faro = ? WHERE id = ?", pasada, sorteoId);
    }

    private int crearLluvia(int total, String extra) throws Exception {
        String cuerpo = "{\"titulo\":\"Canasta navideña\",\"totalNumeros\":" + total
                + ",\"precioPorNumero\":2,\"maxPorPersona\":10,\"modalidad\":\"LLUVIA\"" + extra + "}";
        MvcResult r = mvc.perform(postJson("/api/sorteos", tokenAdmin(), cuerpo)).andExpect(status().isCreated()).andReturn();
        return json(r, "$.id");
    }

    private Usuario clienteLlamado(String correo, String nombre) {
        Usuario u = cliente(correo);
        u.setNombre(nombre);
        return usuarios.save(u);
    }

    @Test
    void creaConValoresPorDefectoYValidaLosLimites() throws Exception {
        int id = crearLluvia(20, "");
        mvc.perform(get("/api/sorteos/" + id))
                .andExpect(jsonPath("$.modalidad").value("LLUVIA"))
                .andExpect(jsonPath("$.cantidadGanadores").value(3))
                .andExpect(jsonPath("$.suplentes").value(2))
                .andExpect(jsonPath("$.algoritmo").value("lecherazos-v1")); // se fija al cerrar

        // el clásico siempre tiene un ganador, aunque se pidan más
        MvcResult c = mvc.perform(postJson("/api/sorteos", tokenAdmin(),
                        "{\"titulo\":\"Moto\",\"totalNumeros\":10,\"precioPorNumero\":2,\"cantidadGanadores\":5,\"suplentes\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.modalidad").value("CLASICO"))
                .andExpect(jsonPath("$.cantidadGanadores").value(1))
                .andExpect(jsonPath("$.suplentes").value(0)).andReturn();
        assertNotNull(json(c, "$.id"));

        mvc.perform(postJson("/api/sorteos", tokenAdmin(),
                        "{\"titulo\":\"X\",\"totalNumeros\":10,\"precioPorNumero\":2,\"modalidad\":\"RULETA\",\"cantidadGanadores\":21,\"suplentes\":11}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.modalidad").exists())
                .andExpect(jsonPath("$.campos.cantidadGanadores").exists())
                .andExpect(jsonPath("$.campos.suplentes").exists());
        // más premios que números
        mvc.perform(postJson("/api/sorteos", tokenAdmin(),
                        "{\"titulo\":\"X\",\"totalNumeros\":2,\"precioPorNumero\":2,\"modalidad\":\"LLUVIA\",\"cantidadGanadores\":3}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void noSeCambiaLaModalidadConNumerosOcupados() throws Exception {
        int id = crearLluvia(20, ",\"cantidadGanadores\":2,\"suplentes\":1");
        // sin ventas sí se puede ajustar
        mvc.perform(put("/api/sorteos/" + id).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"titulo\":\"Canasta\",\"totalNumeros\":20,\"precioPorNumero\":2,\"modalidad\":\"LLUVIA\",\"cantidadGanadores\":4,\"suplentes\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cantidadGanadores").value(4)).andExpect(jsonPath("$.suplentes").value(0));
        comprar(cliente("a@test.com"), id, 1);
        mvc.perform(put("/api/sorteos/" + id).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"titulo\":\"Canasta\",\"totalNumeros\":20,\"precioPorNumero\":2,\"modalidad\":\"CLASICO\"}"))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/sorteos/" + id).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"titulo\":\"Canasta\",\"totalNumeros\":20,\"precioPorNumero\":2,\"cantidadGanadores\":5}"))
                .andExpect(status().isConflict());
        // otros datos sí, y sin enviar la modalidad se conserva
        mvc.perform(put("/api/sorteos/" + id).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"titulo\":\"Canasta grande\",\"totalNumeros\":20,\"precioPorNumero\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.modalidad").value("LLUVIA"))
                .andExpect(jsonPath("$.cantidadGanadores").value(4));
    }

    @Test
    void sorteaPremiosYSuplentesVerificablesYLosMuestraEnLaSala() throws Exception {
        int id = crearLluvia(30, ",\"cantidadGanadores\":3,\"suplentes\":2");
        Usuario ana = clienteLlamado("ana@test.com", "Ana María Pérez");
        Usuario beto = clienteLlamado("beto@test.com", "Beto Ruiz");
        Usuario carla = clienteLlamado("carla@test.com", "Carla");
        Usuario diego = clienteLlamado("diego@test.com", "Diego Salas Toro");
        vender(ana, id, 3, "VENTA01");
        vender(beto, id, 2, "VENTA02");
        vender(carla, id, 2, "VENTA03");
        vender(diego, id, 1, "VENTA04");

        // antes de cerrar la sala no muestra nombres: la lista aún puede cambiar
        mvc.perform(get("/api/sorteos/" + id + "/sala"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.gotas", hasSize(0)))
                .andExpect(jsonPath("$.totalNumeros").value(30))
                .andExpect(jsonPath("$.vendidos").value(8));

        mvc.perform(postJson("/api/sorteos/" + id + "/cerrar", tokenAdmin(), "{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.algoritmo").value("lecherazos-v2"));
        List<Integer> numeros = jdbc.queryForList(
                "SELECT numero FROM boletos WHERE sorteo_id = ? AND estado = 'VENDIDO' ORDER BY numero", Integer.class, id);
        String hash = jdbc.queryForObject("SELECT hash_participantes FROM sorteos WHERE id = ?", String.class, id);
        assertEquals(AlgoritmoLecherazos.hashParticipantesV2(id, numeros), hash);

        // cerrada: los nombres abreviados con su cantidad de números, sin correos ni teléfonos
        MvcResult sala = mvc.perform(get("/api/sorteos/" + id + "/sala").param("v", "visitante-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CERRADO"))
                .andExpect(jsonPath("$.personas").value(4))
                .andExpect(jsonPath("$.numeros").value(8))
                .andExpect(jsonPath("$.gotas[0].nombre").value("Ana M."))
                .andExpect(jsonPath("$.gotas[0].numeros").value(3))
                .andExpect(jsonPath("$.gotas[*].nombre", hasItems("Beto R.", "Carla", "Diego S.")))
                .andExpect(jsonPath("$.espectadores").value(1))
                .andExpect(jsonPath("$.inicioFuncionMs").doesNotExist())
                .andExpect(jsonPath("$.rondaFaroMs").isNumber())
                .andReturn();
        String cuerpoSala = sala.getResponse().getContentAsString();
        assertFalse(cuerpoSala.contains("@test.com"));
        assertFalse(cuerpoSala.contains("999111222"));

        // el sorteo manual no existe en esta modalidad
        mvc.perform(postJson("/api/sorteos/" + id + "/finalizar", tokenAdmin(), "{\"numeroGanador\":" + numeros.get(0) + "}"))
                .andExpect(status().isConflict());

        hacerQueLaRondaYaSeEmitio(id);
        assertEquals(1, tarea.sortearPendientes());

        // lo que publica la verificación alcanza para recalcular todas las posiciones
        MvcResult v = mvc.perform(get("/api/sorteos/" + id + "/verificacion"))
                .andExpect(jsonPath("$.algoritmo").value("lecherazos-v2"))
                .andExpect(jsonPath("$.cantidadGanadores").value(3))
                .andExpect(jsonPath("$.suplentes").value(2))
                .andExpect(jsonPath("$.posiciones", hasSize(5))).andReturn();
        long ronda = ((Number) json(v, "$.rondaFaro")).longValue();
        String aleatoriedad = json(v, "$.aleatoriedad");
        List<Integer> publicados = json(v, "$.numeros");
        var esperado = AlgoritmoLecherazos.derivarPosiciones(id, hash, ronda, aleatoriedad, publicados, 5);
        List<Map<String, Object>> posiciones = json(v, "$.posiciones");
        for (int i = 0; i < 5; i++) {
            assertEquals(esperado.get(i).posicion(), posiciones.get(i).get("posicion"));
            assertEquals(esperado.get(i).numero(), posiciones.get(i).get("numero"));
            assertEquals(esperado.get(i).indice(), posiciones.get(i).get("indice"));
            assertEquals(esperado.get(i).intentos(), posiciones.get(i).get("intentos"));
        }
        assertEquals(esperado.get(0).numero(), (Integer) json(v, "$.numeroGanador"));

        // el detalle y la sala muestran premios y suplentes con el nombre abreviado
        mvc.perform(get("/api/sorteos/" + id))
                .andExpect(jsonPath("$.estado").value("FINALIZADO"))
                .andExpect(jsonPath("$.fechaRealizado").exists())
                .andExpect(jsonPath("$.resultados", hasSize(5)))
                .andExpect(jsonPath("$.resultados[0].premio").value(true))
                .andExpect(jsonPath("$.resultados[2].premio").value(true))
                .andExpect(jsonPath("$.resultados[3].premio").value(false))
                .andExpect(jsonPath("$.resultados[0].numero").value(esperado.get(0).numero()));
        MvcResult final_ = mvc.perform(get("/api/sorteos/" + id + "/sala"))
                .andExpect(jsonPath("$.estado").value("FINALIZADO"))
                .andExpect(jsonPath("$.inicioFuncionMs").isNumber())
                .andExpect(jsonPath("$.resultados", hasSize(5))).andReturn();
        long inicio = ((Number) json(final_, "$.inicioFuncionMs")).longValue();
        long ahora = ((Number) json(final_, "$.ahoraMs")).longValue();
        assertTrue(inicio - ahora <= 3_000 && inicio - ahora > -60_000, "la función empieza unos 3 s después del resultado");

        // cada uno ve su posición en «Mis números»
        int primero = esperado.get(0).numero();
        String duenoDelPrimero = jdbc.queryForObject(
                "SELECT u.correo FROM boletos b JOIN usuarios u ON u.id = b.usuario_id WHERE b.sorteo_id = ? AND b.numero = ?",
                String.class, id, primero);
        Usuario dueno = usuarios.findByCorreoIgnoreCase(duenoDelPrimero).orElseThrow();
        mvc.perform(get("/api/boletos/mis-boletos").header("Authorization", bearer(dueno)))
                .andExpect(jsonPath("$[?(@.numero == " + primero + ")].posicion", contains(1)))
                .andExpect(jsonPath("$[?(@.numero == " + primero + ")].ganador", contains(true)));
        int suplente = esperado.get(4).numero();
        String duenoSuplente = jdbc.queryForObject(
                "SELECT u.correo FROM boletos b JOIN usuarios u ON u.id = b.usuario_id WHERE b.sorteo_id = ? AND b.numero = ?",
                String.class, id, suplente);
        mvc.perform(get("/api/boletos/mis-boletos").header("Authorization", bearer(usuarios.findByCorreoIgnoreCase(duenoSuplente).orElseThrow())))
                .andExpect(jsonPath("$[?(@.numero == " + suplente + ")].posicion", contains(5)))
                .andExpect(jsonPath("$[?(@.numero == " + suplente + ")].suplente", contains(true)))
                .andExpect(jsonPath("$[?(@.numero == " + suplente + ")].ganador", contains(false)));

        // el resultado no se puede corregir ni borrar, ni siquiera desde la base
        assertThrows(Exception.class, () -> jdbc.update("UPDATE resultados_sorteo SET numero = numero + 100 WHERE sorteo_id = ?", id));
        assertThrows(Exception.class, () -> jdbc.update("DELETE FROM resultados_sorteo WHERE sorteo_id = ?", id));
        assertEquals(5, jdbc.queryForObject("SELECT count(*) FROM resultados_sorteo WHERE sorteo_id = ?", Integer.class, id));
    }

    @Test
    void conPocosVendidosSalenTodosLosQueHay() throws Exception {
        int id = crearLluvia(10, ",\"cantidadGanadores\":3,\"suplentes\":2");
        vender(cliente("a@test.com"), id, 2, "VENTA01");
        mvc.perform(postJson("/api/sorteos/" + id + "/cerrar", tokenAdmin(), "{}")).andExpect(status().isOk());
        hacerQueLaRondaYaSeEmitio(id);
        mvc.perform(postJson("/api/sorteos/" + id + "/sortear", tokenAdmin(), "{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("FINALIZADO"));
        mvc.perform(get("/api/sorteos/" + id + "/verificacion")).andExpect(jsonPath("$.posiciones", hasSize(2)));
    }

    @Test
    void elClasicoSigueConLecherazosV1() throws Exception {
        var s = sorteo(10, "1.00", 5);
        vender(cliente("a@test.com"), s.getId(), 2, "VENTA01");
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/cerrar", tokenAdmin(), "{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.algoritmo").value("lecherazos-v1"));
        hacerQueLaRondaYaSeEmitio(s.getId());
        tarea.sortearPendientes();
        mvc.perform(get("/api/sorteos/" + s.getId() + "/verificacion"))
                .andExpect(jsonPath("$.algoritmo").value("lecherazos-v1"))
                .andExpect(jsonPath("$.posiciones", hasSize(0)));
        mvc.perform(get("/api/sorteos/" + s.getId()))
                .andExpect(jsonPath("$.resultados", hasSize(1)))
                .andExpect(jsonPath("$.fechaRealizado").exists());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM resultados_sorteo", Integer.class));
    }

    @Test
    void reaccionesSoloDeLaListaYConLimite() throws Exception {
        int id = crearLluvia(10, "");
        mvc.perform(postJson("/api/sorteos/" + id + "/sala/reaccion", null, "{\"tipo\":\"fuego\"}")).andExpect(status().isNoContent());
        mvc.perform(postJson("/api/sorteos/" + id + "/sala/reaccion", null, "{\"tipo\":\"<script>\"}")).andExpect(status().isBadRequest());
        mvc.perform(postJson("/api/sorteos/9999/sala/reaccion", null, "{\"tipo\":\"fuego\"}")).andExpect(status().isNotFound());
        mvc.perform(get("/api/sorteos/" + id + "/sala"))
                .andExpect(jsonPath("$.reacciones[*].tipo", contains("fuego")));
        // 120 por minuto por IP
        int aceptadas = 0;
        for (int i = 0; i < 125; i++) {
            int estado = mvc.perform(postJson("/api/sorteos/" + id + "/sala/reaccion", null, "{\"tipo\":\"aplauso\"}"))
                    .andReturn().getResponse().getStatus();
            if (estado == 204) {
                aceptadas++;
            } else {
                assertEquals(429, estado);
            }
        }
        assertEquals(117, aceptadas, "120 por minuto, contando las tres peticiones anteriores");
    }
}
