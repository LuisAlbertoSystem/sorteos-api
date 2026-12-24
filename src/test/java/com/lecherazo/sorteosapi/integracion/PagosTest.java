package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.model.Usuario;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PagosTest extends BaseIntegracion {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    private String ids(List<Integer> ids) {
        return ids.toString();
    }

    @Test
    void unCodigoSirveParaVariosNumerosDeLaMismaPersona() throws Exception {
        SorteoDTO s = sorteo(20, "5.00", 10);
        Usuario a = cliente("a@test.com");
        List<Integer> boletos = comprar(a, s.getId(), 3);

        mvc.perform(postJson("/api/boletos/reportar-pago", bearer(a),
                        "{\"boletoIds\":" + ids(boletos) + ",\"codigoPago\":\" ab 12 cd \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].codigoPago").value("AB12CD"))
                .andExpect(jsonPath("$[0].fechaReporte").exists())
                .andExpect(jsonPath("$[0].expiraEn").doesNotExist())
                .andExpect(jsonPath("$[0].sorteoEstado").value("ACTIVO"));
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM boletos WHERE codigo_pago = 'AB12CD'", Integer.class));
    }

    @Test
    void codigoDeOtraPersonaOFormatoInvalidoSeRechaza() throws Exception {
        SorteoDTO s = sorteo(20, "5.00", 10);
        Usuario a = cliente("a@test.com");
        Usuario b = cliente("b@test.com");
        List<Integer> deA = comprar(a, s.getId(), 1);
        List<Integer> deB = comprar(b, s.getId(), 1);

        mvc.perform(postJson("/api/boletos/reportar-pago", bearer(a), "{\"boletoIds\":" + ids(deA) + ",\"codigoPago\":\"123456\"}"))
                .andExpect(status().isOk());
        // otra persona intenta usar el mismo código
        mvc.perform(postJson("/api/boletos/reportar-pago", bearer(b), "{\"boletoIds\":" + ids(deB) + ",\"codigoPago\":\"123456\"}"))
                .andExpect(status().isConflict());
        mvc.perform(postJson("/api/boletos/" + deB.get(0) + "/reportar-pago", bearer(b), "{\"codigoPago\":\"123456\"}"))
                .andExpect(status().isConflict());
        // formato
        mvc.perform(postJson("/api/boletos/" + deB.get(0) + "/reportar-pago", bearer(b), "{\"codigoPago\":\"12-34\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(postJson("/api/boletos/" + deB.get(0) + "/reportar-pago", bearer(b), "{\"codigoPago\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.codigoPago").exists());
        // un boleto ajeno es 403
        mvc.perform(postJson("/api/boletos/" + deA.get(0) + "/reportar-pago", bearer(b), "{\"codigoPago\":\"ZZZZZZ\"}"))
                .andExpect(status().isForbidden());
        // y uno que no existe, 404
        mvc.perform(postJson("/api/boletos/99999/reportar-pago", bearer(b), "{\"codigoPago\":\"ZZZZZZ\"}"))
                .andExpect(status().isNotFound());
        // ya tiene código: no se puede reportar de nuevo
        mvc.perform(postJson("/api/boletos/" + deA.get(0) + "/reportar-pago", bearer(a), "{\"codigoPago\":\"QQQQQQ\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void reportarPagoEnPeticionesSimultaneasConElMismoCodigoSoloUnoGana() throws Exception {
        SorteoDTO s = sorteo(20, "5.00", 10);
        Usuario a = cliente("a@test.com");
        Usuario b = cliente("b@test.com");
        List<Integer> deA = comprar(a, s.getId(), 1);
        List<Integer> deB = comprar(b, s.getId(), 1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var inicio = new java.util.concurrent.CountDownLatch(1);
        var fa = pool.submit(() -> { inicio.await(); return mvc.perform(postJson("/api/boletos/reportar-pago", bearer(a),
                "{\"boletoIds\":" + ids(deA) + ",\"codigoPago\":\"MISMO99\"}")).andReturn().getResponse().getStatus(); });
        var fb = pool.submit(() -> { inicio.await(); return mvc.perform(postJson("/api/boletos/reportar-pago", bearer(b),
                "{\"boletoIds\":" + ids(deB) + ",\"codigoPago\":\"MISMO99\"}")).andReturn().getResponse().getStatus(); });
        inicio.countDown();
        int x = fa.get(30, java.util.concurrent.TimeUnit.SECONDS), y = fb.get(30, java.util.concurrent.TimeUnit.SECONDS);
        pool.shutdown();
        assertEquals(200 + 409, x + y, "uno 200 y el otro 409: " + x + "/" + y);
    }

    @Test
    void comprobanteSeGuardaPrivadoYSoloElAdminLoVe() throws Exception {
        SorteoDTO s = sorteo(20, "5.00", 10);
        Usuario a = cliente("a@test.com");
        Usuario b = cliente("b@test.com");
        List<Integer> deA = comprar(a, s.getId(), 2);

        MockMultipartFile archivo = new MockMultipartFile("archivo", "voucher.png", "image/png", PNG);
        mvc.perform(multipart("/api/boletos/comprobante").file(archivo)
                        .param("boletoIds", String.valueOf(deA.get(0))).param("boletoIds", String.valueOf(deA.get(1)))
                        .header("Authorization", bearer(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tieneComprobante").value(true));

        // otra persona no puede subir sobre boletos ajenos
        mvc.perform(multipart("/api/boletos/comprobante").file(archivo).param("boletoIds", String.valueOf(deA.get(0)))
                        .header("Authorization", bearer(b)))
                .andExpect(status().isForbidden());

        // un archivo que no es imagen se rechaza aunque diga serlo
        MockMultipartFile falso = new MockMultipartFile("archivo", "x.png", "image/png", "<html>".getBytes());
        mvc.perform(multipart("/api/boletos/comprobante").file(falso).param("boletoIds", String.valueOf(deA.get(0)))
                        .header("Authorization", bearer(a)))
                .andExpect(status().isBadRequest());

        // el admin lo ve; el cliente no
        mvc.perform(get("/api/admin/boletos/" + deA.get(0) + "/comprobante").header("Authorization", tokenAdmin()))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get("/api/admin/boletos/" + deA.get(0) + "/comprobante").header("Authorization", bearer(a)))
                .andExpect(status().isForbidden());

        // el nombre del archivo guardado NO sale por /uploads
        String nombre = jdbc.queryForObject("SELECT comprobante FROM boletos WHERE id = ?", String.class, deA.get(0));
        assertNotNull(nombre);
        mvc.perform(get("/uploads/" + nombre)).andExpect(status().isNotFound());
        // y un boleto sin comprobante da 404
        mvc.perform(get("/api/admin/boletos/99999/comprobante").header("Authorization", tokenAdmin())).andExpect(status().isNotFound());
    }

    @Test
    void confirmarYLiberarEnBloqueConAuditoria() throws Exception {
        SorteoDTO s = sorteo(20, "5.00", 10);
        Usuario a = cliente("a@test.com");
        List<Integer> boletos = comprar(a, s.getId(), 3);
        mvc.perform(postJson("/api/boletos/reportar-pago", bearer(a), "{\"boletoIds\":" + ids(boletos.subList(0, 2)) + ",\"codigoPago\":\"PAGO01\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/boletos/pendientes-confirmar").header("Authorization", tokenAdmin()))
                .andExpect(jsonPath("$.length()").value(2));

        // confirmar uno sin código reportado: 409 y no cambia nada
        mvc.perform(postJson("/api/admin/pagos/confirmar", tokenAdmin(), "{\"boletoIds\":" + ids(boletos) + "}"))
                .andExpect(status().isConflict());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM boletos WHERE estado = 'VENDIDO'", Integer.class));

        mvc.perform(postJson("/api/admin/pagos/confirmar", tokenAdmin(), "{\"boletoIds\":" + ids(boletos.subList(0, 2)) + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].estado").value("VENDIDO"));
        mvc.perform(postJson("/api/admin/pagos/liberar", tokenAdmin(), "{\"boletoIds\":" + ids(boletos.subList(0, 1)) + "}"))
                .andExpect(status().isConflict()); // ya vendido
        mvc.perform(postJson("/api/admin/pagos/liberar", tokenAdmin(), "{\"boletoIds\":" + ids(boletos.subList(2, 3)) + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].estado").value("DISPONIBLE"));

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM auditoria WHERE accion = 'PAGO_CONFIRMADO'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM auditoria WHERE accion = 'RESERVA_LIBERADA'", Integer.class));
        mvc.perform(postJson("/api/admin/pagos/confirmar", tokenAdmin(), "{\"boletoIds\":[]}")).andExpect(status().isBadRequest());
    }

    @Test
    void misBoletosMuestraExpiraEnYGanador() throws Exception {
        SorteoDTO s = sorteo(20, "5.00", 10);
        Usuario a = cliente("a@test.com");
        comprar(a, s.getId(), 1);
        mvc.perform(get("/api/boletos/mis-boletos").header("Authorization", bearer(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].expiraEn").exists())
                .andExpect(jsonPath("$[0].tieneComprobante").value(false))
                .andExpect(jsonPath("$[0].ganador").value(false))
                .andExpect(jsonPath("$[0].sorteoEstado").value("ACTIVO"));
    }

    @Test
    void laLimpiezaLiberaLasReservasVencidasSinCodigo() throws Exception {
        SorteoDTO s = sorteo(20, "5.00", 10);
        Usuario a = cliente("a@test.com");
        List<Integer> boletos = comprar(a, s.getId(), 2);
        mvc.perform(postJson("/api/boletos/" + boletos.get(0) + "/reportar-pago", bearer(a), "{\"codigoPago\":\"PAGADO1\"}")).andExpect(status().isOk());
        jdbc.update("UPDATE boletos SET fecha_compra = fecha_compra - interval '3 hours' WHERE usuario_id IS NOT NULL");
        int liberados = limpieza.liberarReservasVencidas();
        assertEquals(1, liberados, "solo la que no tiene código reportado");
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM boletos WHERE estado = 'RESERVADO'", Integer.class));
    }

    @org.springframework.beans.factory.annotation.Autowired
    com.lecherazo.sorteosapi.service.LimpiezaReservasService limpieza;
}
