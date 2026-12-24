package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.verificable.AlgoritmoLecherazos;
import com.lecherazo.sorteosapi.verificable.TareaSorteoAutomatico;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SorteoFlujoTest extends BaseIntegracion {

    @Autowired TareaSorteoAutomatico tarea;

    /** Compra y confirma n números para un cliente. */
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

    @Test
    void crearEditarYReglasDeEdicion() throws Exception {
        String cuerpo = "{\"titulo\":\"Moto\",\"premio\":\"Una moto\",\"bases\":\"Bases...\",\"totalNumeros\":10,\"precioPorNumero\":10.50}";
        MvcResult r = mvc.perform(postJson("/api/sorteos", tokenAdmin(), cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.maxPorPersona").value(10))
                .andExpect(jsonPath("$.metodo").value("VERIFICABLE"))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.disponibles").value(10))
                .andExpect(jsonPath("$.premio").value("Una moto")).andReturn();
        int id = json(r, "$.id");

        // se puede cambiar el precio mientras nada esté ocupado
        mvc.perform(put("/api/sorteos/" + id).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"titulo\":\"Moto\",\"totalNumeros\":12,\"precioPorNumero\":12,\"maxPorPersona\":4}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.disponibles").value(12))
                .andExpect(jsonPath("$.maxPorPersona").value(4));

        Usuario a = cliente("a@test.com");
        comprar(a, id, 1);
        // con un número reservado: ya no se cambia el precio, pero sí otros datos
        mvc.perform(put("/api/sorteos/" + id).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"titulo\":\"Moto\",\"totalNumeros\":12,\"precioPorNumero\":20}"))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/sorteos/" + id).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"titulo\":\"Moto nueva\",\"totalNumeros\":12,\"precioPorNumero\":12}"))
                .andExpect(status().isOk());

        // validaciones
        mvc.perform(postJson("/api/sorteos", tokenAdmin(), "{\"titulo\":\"\",\"totalNumeros\":0,\"precioPorNumero\":-1,\"maxPorPersona\":500}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.titulo").exists())
                .andExpect(jsonPath("$.campos.totalNumeros").exists())
                .andExpect(jsonPath("$.campos.precioPorNumero").exists())
                .andExpect(jsonPath("$.campos.maxPorPersona").exists());
        mvc.perform(get("/api/sorteos/9999")).andExpect(status().isNotFound()).andExpect(jsonPath("$.mensaje").exists());
        mvc.perform(get("/api/sorteos/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void noSePuedeEditarUnSorteoCerradoNiEliminarUnoConNumeros() throws Exception {
        SorteoDTO s = sorteo(10, "5.00", 5);
        Usuario a = cliente("a@test.com");
        vender(a, s.getId(), 1, "VENTA01");
        mvc.perform(delete("/api/sorteos/" + s.getId()).header("Authorization", tokenAdmin())).andExpect(status().isConflict());
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/cerrar", tokenAdmin(), "{}")).andExpect(status().isOk());
        mvc.perform(put("/api/sorteos/" + s.getId()).header("Authorization", tokenAdmin()).contentType("application/json")
                        .content("{\"titulo\":\"X\",\"totalNumeros\":10,\"precioPorNumero\":5}"))
                .andExpect(status().isConflict());
        // sorteo vacío se puede eliminar
        SorteoDTO vacio = sorteo(3, "1.00", 1);
        mvc.perform(delete("/api/sorteos/" + vacio.getId()).header("Authorization", tokenAdmin())).andExpect(status().isNoContent());
    }

    @Test
    void cerrarExigeSinPagosPendientesYConVendidos() throws Exception {
        SorteoDTO s = sorteo(10, "5.00", 5);
        Usuario a = cliente("a@test.com");
        Usuario b = cliente("b@test.com");
        // sin vendidos: 400
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/cerrar", tokenAdmin(), "{}")).andExpect(status().isBadRequest());

        vender(a, s.getId(), 2, "VENTA01");
        // b reserva y reporta pero nadie confirma: pendiente
        List<Integer> deB = comprar(b, s.getId(), 1);
        mvc.perform(postJson("/api/boletos/reportar-pago", bearer(b), "{\"boletoIds\":" + deB + ",\"codigoPago\":\"VENTA02\"}")).andExpect(status().isOk());
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/cerrar", tokenAdmin(), "{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Confirma o libera los 1 pagos pendientes antes de cerrar"));
        mvc.perform(postJson("/api/admin/pagos/liberar", tokenAdmin(), "{\"boletoIds\":" + deB + "}")).andExpect(status().isOk());

        // una reserva sin pagar se libera al cerrar
        comprar(b, s.getId(), 1);
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/cerrar", tokenAdmin(), "{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CERRADO"))
                .andExpect(jsonPath("$.rondaFaro").isNumber())
                .andExpect(jsonPath("$.rondaFaroFecha").exists())
                .andExpect(jsonPath("$.fechaCierre").exists())
                .andExpect(jsonPath("$.reservados").value(0))
                .andExpect(jsonPath("$.vendidos").value(2))
                .andExpect(jsonPath("$.disponibles").value(8));

        // ya no se compra ni se cierra otra vez
        mvc.perform(postJson("/api/boletos/comprar/" + s.getId(), bearer(b), "{}")).andExpect(status().isConflict());
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/cerrar", tokenAdmin(), "{}")).andExpect(status().isConflict());
    }

    @Test
    void sortearVerificableYVerificacionPublicaCoherente() throws Exception {
        SorteoDTO s = sorteo(30, "5.00", 10);
        Usuario a = cliente("a@test.com");
        Usuario b = cliente("b@test.com");
        vender(a, s.getId(), 4, "VENTA01");
        vender(b, s.getId(), 3, "VENTA02");
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/cerrar", tokenAdmin(), "{}")).andExpect(status().isOk());

        // la ronda es futura: todavía no se puede sortear
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/sortear", tokenAdmin(), "{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("La señal del faro llega en")));
        // la verificación pública ya muestra la lista congelada, sin resultado
        mvc.perform(get("/api/sorteos/" + s.getId() + "/verificacion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.algoritmo").value("lecherazos-v1"))
                .andExpect(jsonPath("$.numeros.length()").value(7))
                .andExpect(jsonPath("$.aleatoriedad").doesNotExist())
                .andExpect(jsonPath("$.cadenaFaro").value(AlgoritmoLecherazos.CADENA_FARO));

        hacerQueLaRondaYaSeEmitio(s.getId());

        // faro caído: 503 y el sorteo sigue CERRADO
        faro.caido = true;
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/sortear", tokenAdmin(), "{}")).andExpect(status().isServiceUnavailable());
        assertEquals(0, tarea.sortearPendientes(), "la tarea tolera el fallo y reintenta después");
        faro.caido = false;

        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/sortear", tokenAdmin(), "{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FINALIZADO"))
                .andExpect(jsonPath("$.metodo").value("VERIFICABLE"))
                .andExpect(jsonPath("$.numeroGanador").isNumber())
                .andExpect(jsonPath("$.ganadorNombre").value("Ana M."));

        // sortear de nuevo: 409
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/sortear", tokenAdmin(), "{}")).andExpect(status().isConflict());

        MvcResult v = mvc.perform(get("/api/sorteos/" + s.getId() + "/verificacion")).andExpect(status().isOk()).andReturn();
        List<Integer> numeros = json(v, "$.numeros");
        String hash = json(v, "$.hashParticipantes");
        String aleatoriedad = json(v, "$.aleatoriedad");
        String firma = json(v, "$.firma");
        long ronda = ((Number) json(v, "$.rondaFaro")).longValue();
        int intentos = json(v, "$.intentos");
        int indice = json(v, "$.indiceGanador");
        int ganador = json(v, "$.numeroGanador");

        // lo que haría el navegador: recalcular todo desde los datos públicos
        assertEquals(7, numeros.size());
        assertEquals(numeros.stream().sorted().toList(), numeros, "ascendentes");
        assertEquals(AlgoritmoLecherazos.hashParticipantes(s.getId(), numeros), hash);
        assertEquals(AlgoritmoLecherazos.aleatoriedadDeFirma(firma), aleatoriedad);
        var calculado = AlgoritmoLecherazos.derivarGanador(s.getId(), hash, ronda, aleatoriedad, numeros.size());
        assertEquals(calculado.indice(), indice);
        assertEquals(calculado.intentos(), intentos);
        assertEquals(numeros.get(indice), ganador);
        // los vendidos reales son exactamente esos números
        List<Integer> vendidosBD = jdbc.queryForList("SELECT numero FROM boletos WHERE sorteo_id = ? AND estado = 'VENDIDO' ORDER BY numero", Integer.class, s.getId());
        assertEquals(vendidosBD, numeros);

        // el ganador se ve marcado en su boleto
        int dueño = jdbc.queryForObject("SELECT usuario_id FROM boletos WHERE sorteo_id = ? AND numero = ?", Integer.class, s.getId(), ganador);
        Usuario ganadorUsuario = usuarios.findById((long) dueño).orElseThrow();
        mvc.perform(get("/api/boletos/mis-boletos").header("Authorization", bearer(ganadorUsuario)))
                .andExpect(jsonPath("$[?(@.numero == " + ganador + ")].ganador").value(true));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM auditoria WHERE accion IN ('SORTEO_CERRADO')", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM auditoria WHERE accion = 'SORTEO_REALIZADO'", Integer.class));
    }

    @Test
    void laTareaProgramadaSortea() throws Exception {
        SorteoDTO s = sorteo(10, "5.00", 10);
        Usuario a = cliente("a@test.com");
        vender(a, s.getId(), 2, "VENTA01");
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/cerrar", tokenAdmin(), "{}")).andExpect(status().isOk());

        assertEquals(0, tarea.sortearPendientes(), "la ronda aún es futura");
        hacerQueLaRondaYaSeEmitio(s.getId());
        assertEquals(1, tarea.sortearPendientes());
        mvc.perform(get("/api/sorteos/" + s.getId())).andExpect(jsonPath("$.estado").value("FINALIZADO"));
        assertEquals(0, tarea.sortearPendientes());
        assertEquals("sistema", jdbc.queryForObject("SELECT correo FROM auditoria WHERE accion = 'SORTEO_REALIZADO'", String.class));
    }

    @Test
    void finalizarManualYCancelar() throws Exception {
        SorteoDTO s = sorteo(10, "5.00", 10);
        Usuario a = cliente("a@test.com");
        vender(a, s.getId(), 1, "VENTA01");
        int vendido = jdbc.queryForObject("SELECT numero FROM boletos WHERE estado = 'VENDIDO'", Integer.class);

        // número libre no puede ganar
        int libre = jdbc.queryForObject("SELECT numero FROM boletos WHERE estado = 'DISPONIBLE' LIMIT 1", Integer.class);
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/finalizar", tokenAdmin(), "{\"numeroGanador\":" + libre + "}")).andExpect(status().isBadRequest());
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/finalizar", tokenAdmin(), "{\"numeroGanador\":" + vendido + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metodo").value("MANUAL"))
                .andExpect(jsonPath("$.estado").value("FINALIZADO"))
                .andExpect(jsonPath("$.numeroGanador").value(vendido));
        mvc.perform(postJson("/api/sorteos/" + s.getId() + "/cancelar", tokenAdmin(), "{}")).andExpect(status().isConflict());
        mvc.perform(get("/api/sorteos/" + s.getId() + "/verificacion")).andExpect(jsonPath("$.metodo").value("MANUAL"));

        // cancelar un sorteo cerrado genera devoluciones por lo vendido
        SorteoDTO s2 = sorteo(10, "5.00", 10);
        vender(a, s2.getId(), 2, "VENTA03");
        mvc.perform(postJson("/api/sorteos/" + s2.getId() + "/cerrar", tokenAdmin(), "{}")).andExpect(status().isOk());
        mvc.perform(postJson("/api/sorteos/" + s2.getId() + "/cancelar", tokenAdmin(), "{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADO"));
        mvc.perform(get("/api/admin/devoluciones").header("Authorization", tokenAdmin()))
                .andExpect(jsonPath("$.length()").value(2));
        // un usuario con devoluciones no se puede eliminar
        mvc.perform(delete("/api/usuarios/" + a.getId()).header("Authorization", tokenAdmin())).andExpect(status().isConflict());
    }

    @Test
    void estadisticasYCsvUsanConsultasAgregadas() throws Exception {
        SorteoDTO s = sorteo(10, "5.00", 10);
        Usuario a = cliente("a@test.com");
        vender(a, s.getId(), 2, "VENTA01");
        comprar(a, s.getId(), 1);
        mvc.perform(get("/api/admin/estadisticas").header("Authorization", tokenAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sorteosActivos").value(1))
                .andExpect(jsonPath("$.numerosVendidos").value(2))
                .andExpect(jsonPath("$.numerosReservados").value(1))
                .andExpect(jsonPath("$.numerosDisponibles").value(7))
                .andExpect(jsonPath("$.pagosPorConfirmar").value(0))
                .andExpect(jsonPath("$.totalUsuarios").value(2))
                .andExpect(jsonPath("$.ingresosConfirmados").value(10.0))
                .andExpect(jsonPath("$.sorteos[0].vendidos").value(2))
                .andExpect(jsonPath("$.sorteos[0].reservados").value(1))
                .andExpect(jsonPath("$.reservasUltimos7Dias.length()").value(7))
                .andExpect(jsonPath("$.reservasUltimos7Dias[6].reservas").value(3));
        MvcResult csv = mvc.perform(get("/api/admin/reportes/ventas.csv").header("Authorization", tokenAdmin()))
                .andExpect(status().isOk()).andReturn();
        String cuerpo = csv.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(4, cuerpo.trim().split("\n").length, "encabezado + 3 ocupados");
    }

    @Test
    void listaDeSorteosTraeLosConteosSinConsultasPorSorteo() throws Exception {
        SorteoDTO s1 = sorteo(10, "5.00", 10);
        SorteoDTO s2 = sorteo(4, "5.00", 10);
        Usuario a = cliente("a@test.com");
        comprar(a, s1.getId(), 2);
        mvc.perform(get("/api/sorteos"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.id == " + s1.getId() + ")].reservados").value(2))
                .andExpect(jsonPath("$[?(@.id == " + s2.getId() + ")].disponibles").value(4));
        mvc.perform(get("/api/sorteos/" + s1.getId() + "/mapa"))
                .andExpect(jsonPath("$.total").value(10))
                .andExpect(jsonPath("$.estados").value(org.hamcrest.Matchers.matchesPattern("^[DRV]{10}$")));
    }
}
