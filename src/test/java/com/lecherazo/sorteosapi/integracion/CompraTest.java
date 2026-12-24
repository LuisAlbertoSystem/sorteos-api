package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.model.Usuario;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CompraTest extends BaseIntegracion {

    @Test
    void compraAlAzarSinCuerpoReservaUnNumero() throws Exception {
        SorteoDTO s = sorteo(10, "5.00", 5);
        Usuario c = cliente("a@test.com");
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(c), "").content(new byte[0]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boletos.length()").value(1))
                .andExpect(jsonPath("$.total").value(5.0))
                .andExpect(jsonPath("$.monto").value(5.0))
                .andExpect(jsonPath("$.expiraEn").exists())
                .andExpect(jsonPath("$.boletoId").exists())
                .andExpect(jsonPath("$.sorteoTitulo").value("Sorteo de prueba"));
        mvc.perform(get("/api/sorteos/" + s.getId())).andExpect(jsonPath("$.reservados").value(1))
                .andExpect(jsonPath("$.disponibles").value(9)).andExpect(jsonPath("$.vendidos").value(0));
    }

    @Test
    void compraPorCantidadYPorNumerosConcretos() throws Exception {
        SorteoDTO s = sorteo(10, "5.00", 5);
        Usuario c = cliente("a@test.com");
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(c), "{\"cantidad\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.boletos.length()").value(2))
                .andExpect(jsonPath("$.total").value(10.0));
        // números concretos (los que sigan libres)
        String estados = json(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/sorteos/" + s.getId() + "/mapa")).andReturn(), "$.estados");
        int libre1 = estados.indexOf('D');
        int libre2 = estados.indexOf('D', libre1 + 1);
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(c), "{\"numeros\":[" + libre2 + "," + libre1 + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.boletos.length()").value(2))
                .andExpect(jsonPath("$.boletos[0].numero").value(libre1));
    }

    @Test
    void numeroYaTomadoDa409ConElNumero() throws Exception {
        SorteoDTO s = sorteo(30, "5.00", 5);
        Usuario a = cliente("a@test.com");
        Usuario b = cliente("b@test.com");
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(a), "{\"numeros\":[23]}")).andExpect(status().isOk());
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(b), "{\"numeros\":[7,23]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("El número 23 ya no está disponible"));
        // la compra fallida no dejó reservado el 7
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(b), "{\"numeros\":[7]}")).andExpect(status().isOk());
    }

    @Test
    void numeroFueraDeRangoYRepetidosDan400() throws Exception {
        SorteoDTO s = sorteo(10, "5.00", 5);
        Usuario a = cliente("a@test.com");
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(a), "{\"numeros\":[99]}")).andExpect(status().isBadRequest());
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(a), "{\"numeros\":[2,2]}")).andExpect(status().isBadRequest());
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(a), "{\"cantidad\":0}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.cantidad").exists());
    }

    @Test
    void respetaElMaximoPorPersona() throws Exception {
        SorteoDTO s = sorteo(20, "5.00", 3);
        Usuario a = cliente("a@test.com");
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(a), "{\"cantidad\":3}")).andExpect(status().isOk());
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(a), "{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Puedes tener hasta 3 números en este sorteo"));
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(a), "{\"cantidad\":4}")).andExpect(status().isConflict());
    }

    @Test
    void respetaElMaximoSinPagarEntreTodosLosSorteos() throws Exception {
        SorteoDTO s1 = sorteo(50, "1.00", 100);
        SorteoDTO s2 = sorteo(50, "1.00", 100);
        Usuario a = cliente("a@test.com");
        mvc.perform(postJson("/api/boletos/comprar/" + s1.getId(), bearer(a), "{\"cantidad\":6}")).andExpect(status().isOk());
        mvc.perform(postJson("/api/boletos/comprar/" + s2.getId(), bearer(a), "{\"cantidad\":4}")).andExpect(status().isOk());
        mvc.perform(postJson("/api/boletos/comprar/" + s2.getId(), bearer(a), "{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("sin pagar")));
    }

    @Test
    void sorteoInexistenteInactivoYAgotado() throws Exception {
        Usuario a = cliente("a@test.com");
        mvc.perform(postJson("/api/boletos/comprar/9999", bearer(a), "{}")).andExpect(status().isNotFound());

        SorteoDTO s = sorteo(2, "1.00", 10);
        Usuario b = cliente("b@test.com");
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(a), "{\"cantidad\":2}")).andExpect(status().isOk());
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(b), "{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Ya no quedan números disponibles en este sorteo"));
    }

    @Test
    void veinteCompradoresALaVezEnUnSorteoDeDiezNumeros() throws Exception {
        SorteoDTO s = sorteo(10, "5.00", 5);
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tokens.add(bearer(cliente("hilo" + i + "@test.com")));
        }
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Integer>> resultados = new ArrayList<>();
        for (String token : tokens) {
            resultados.add(pool.submit(() -> {
                salida.await();
                MvcResult r = mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), token, "{}")).andReturn();
                return r.getResponse().getStatus();
            }));
        }
        salida.countDown();
        int ok = 0, conflicto = 0;
        for (Future<Integer> f : resultados) {
            int estado = f.get(60, TimeUnit.SECONDS);
            if (estado == 200) ok++;
            else if (estado == 409) conflicto++;
            else fail("Estado inesperado: " + estado);
        }
        pool.shutdown();

        assertEquals(10, ok, "exactamente 10 reservas");
        assertEquals(10, conflicto);
        List<Integer> numeros = jdbc.queryForList("SELECT numero FROM boletos WHERE sorteo_id = ? AND estado = 'RESERVADO'", Integer.class, s.getId());
        assertEquals(10, numeros.size());
        assertEquals(10, new HashSet<>(numeros).size(), "sin números duplicados");
        Set<Integer> dueños = new HashSet<>(jdbc.queryForList("SELECT usuario_id FROM boletos WHERE sorteo_id = ? AND estado = 'RESERVADO'", Integer.class, s.getId()));
        assertEquals(10, dueños.size(), "cada reserva es de un comprador distinto");
    }

    @Test
    void ElMismoUsuarioNoSuperaSuLimiteConPeticionesSimultaneas() throws Exception {
        SorteoDTO s = sorteo(100, "1.00", 3);
        String token = bearer(cliente("rapido@test.com"));
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Integer>> fs = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            fs.add(pool.submit(() -> {
                salida.await();
                return mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), token, "{}")).andReturn().getResponse().getStatus();
            }));
        }
        salida.countDown();
        for (Future<Integer> f : fs) f.get(60, TimeUnit.SECONDS);
        pool.shutdown();
        Integer reservados = jdbc.queryForObject("SELECT count(*) FROM boletos WHERE sorteo_id = ? AND estado = 'RESERVADO'", Integer.class, s.getId());
        assertEquals(3, reservados, "el límite por persona es atómico");
    }

    @Test
    void limiteDeComprasPorUsuarioDa429ConRetryAfter() throws Exception {
        SorteoDTO s = sorteo(100, "1.00", 100);
        String token = bearer(cliente("insistente@test.com"));
        int exito = 0;
        for (int i = 0; i < 20; i++) {
            // a partir de 10 reservas sin pagar responde 409, pero igualmente cuenta para el límite de peticiones
            mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), token, "{}"));
            exito++;
        }
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), token, "{}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.mensaje").exists());
    }
}
