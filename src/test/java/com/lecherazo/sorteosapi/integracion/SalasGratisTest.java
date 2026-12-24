package com.lecherazo.sorteosapi.integracion;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.gratis.Alias;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.verificable.TareaSorteoAutomatico;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Salas gratuitas con alias, código corto, ajustes de la transmisión y cierre programado. */
class SalasGratisTest extends BaseIntegracion {

    @Autowired TareaSorteoAutomatico tarea;

    private static final String DISP_A = "dispositivo-aaaa-0001";
    private static final String DISP_B = "dispositivo-bbbb-0002";

    private MvcResult unirse(long id, String token, String alias, String disp) throws Exception {
        String cuerpo = "{\"alias\":" + (alias == null ? "null" : "\"" + alias + "\"")
                + ",\"dispositivo\":" + (disp == null ? "null" : "\"" + disp + "\"") + "}";
        return mvc.perform(postJson("/api/sorteos/" + id + "/unirse", token, cuerpo)).andReturn();
    }

    @Test
    void entrarConAliasDaUnNumeroYUnaSesionDeInvitado() throws Exception {
        admin();
        SorteoDTO s = salaGratis(50);
        assertThat(s.getCodigo()).matches("[A-Z2-9]{4,8}");
        assertThat(s.getPrecioPorNumero()).isEqualByComparingTo("0");

        MvcResult r = unirse(s.getId(), null, "Rosita  del Sur", DISP_A);
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat((String) json(r, "$.alias")).isEqualTo("Rosita del Sur");
        assertThat((Boolean) json(r, "$.nuevo")).isTrue();
        assertThat((Boolean) json(r, "$.invitado")).isTrue();
        int numero = json(r, "$.numero");
        assertThat(numero).isBetween(1, 50);

        // La sala muestra la gota con el alias completo (los invitados eligen su alias para mostrarlo)
        mvc.perform(get("/api/sorteos/" + s.getId() + "/sala"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceso").value("GRATIS"))
                .andExpect(jsonPath("$.codigo").value(s.getCodigo()))
                .andExpect(jsonPath("$.gotas[0].nombre").value("Rosita del Sur"))
                .andExpect(jsonPath("$.nuevos[0].nombre").value("Rosita del Sur"))
                .andExpect(jsonPath("$.vendidos").value(1));
    }

    @Test
    void volverAEntrarDevuelveElMismoNumeroSinDuplicar() throws Exception {
        admin();
        SorteoDTO s = salaGratis(50);
        MvcResult primero = unirse(s.getId(), null, "Pepe", DISP_A);
        String token = "Bearer " + json(primero, "$.token");
        int numero = json(primero, "$.numero");

        // Con su sesión guardada (recarga de la página)
        MvcResult otraVez = unirse(s.getId(), token, "Pepe", DISP_A);
        assertThat((Integer) json(otraVez, "$.numero")).isEqualTo(numero);
        assertThat((Boolean) json(otraVez, "$.nuevo")).isFalse();

        // Sin sesión (borró el almacenamiento) pero desde el mismo navegador y alias
        MvcResult sinSesion = unirse(s.getId(), null, "Pepe", DISP_A);
        assertThat((Integer) json(sinSesion, "$.numero")).isEqualTo(numero);

        // Otra persona con el mismo alias, en otro celular, es otra participación
        MvcResult otro = unirse(s.getId(), null, "Pepe", DISP_B);
        assertThat((Integer) json(otro, "$.numero")).isNotEqualTo(numero);

        Integer vendidos = jdbc.queryForObject("SELECT count(*) FROM boletos WHERE sorteo_id=? AND estado='VENDIDO'", Integer.class, s.getId());
        assertThat(vendidos).isEqualTo(2);
    }

    @Test
    void dosToquesALaVezDesdeElMismoCelularDanUnSoloNumero() throws Exception {
        admin();
        SorteoDTO s = salaGratis(100);
        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch salida = new CountDownLatch(1);
        Set<Integer> numeros = ConcurrentHashMap.newKeySet();
        List<Throwable> fallos = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            pool.submit(() -> {
                try {
                    salida.await();
                    MvcResult r = unirse(s.getId(), null, "Doble Toque", DISP_A);
                    numeros.add(json(r, "$.numero"));
                } catch (Throwable t) {
                    synchronized (fallos) { fallos.add(t); }
                }
            });
        }
        salida.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        assertThat(fallos).isEmpty();
        assertThat(numeros).hasSize(1);
        Integer vendidos = jdbc.queryForObject("SELECT count(*) FROM boletos WHERE sorteo_id=? AND estado='VENDIDO'", Integer.class, s.getId());
        assertThat(vendidos).isEqualTo(1);
    }

    @Test
    void muchasPersonasALaVezNuncaRepitenNumero() throws Exception {
        admin();
        SorteoDTO s = salaGratis(40);
        int personas = 50; // más personas que números: 40 entran, 10 encuentran la sala llena
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch salida = new CountDownLatch(1);
        Set<Integer> numeros = ConcurrentHashMap.newKeySet();
        List<Integer> estados = java.util.Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < personas; i++) {
            int n = i;
            pool.submit(() -> {
                try {
                    salida.await();
                    MvcResult r = unirse(s.getId(), null, "Persona " + n, "disp-concurrente-" + String.format("%06d", n));
                    estados.add(r.getResponse().getStatus());
                    if (r.getResponse().getStatus() == 200) {
                        numeros.add(json(r, "$.numero"));
                    }
                } catch (Throwable t) {
                    estados.add(-1);
                }
            });
        }
        salida.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        assertThat(estados).hasSize(personas).doesNotContain(-1, 500);
        assertThat(estados.stream().filter(e -> e == 200).count()).isEqualTo(40);
        assertThat(estados.stream().filter(e -> e == 409).count()).isEqualTo(10);
        assertThat(numeros).hasSize(40);
    }

    @Test
    void aliasInvalidosSeRechazan() throws Exception {
        admin();
        SorteoDTO s = salaGratis(20);
        for (String malo : List.of("a", "p.u.t.a", "Admin", "XENO oficial", "<script>", "ganador123", "ctm")) {
            MvcResult r = unirse(s.getId(), null, malo, DISP_A);
            assertThat(r.getResponse().getStatus()).as(malo).isEqualTo(400);
        }
        assertThat(unirse(s.getId(), null, null, DISP_A).getResponse().getStatus()).isEqualTo(400);
        // Nombres comunes que contienen sílabas parecidas a groserías sí pasan
        for (String bueno : List.of("Penélope", "Maricarmen", "Esperanza", "Año Nuevo", "José_23", "Ñaño")) {
            assertThat(Alias.validar(bueno)).as(bueno).isNotNull();
        }
        assertThatThrownBy(() -> Alias.validar("p3nd3j0")).isInstanceOf(RuntimeException.class);
    }

    @Test
    void elInvitadoNoPuedeComprarNiEntrarASuCuenta() throws Exception {
        admin();
        SorteoDTO gratis = salaGratis(20);
        SorteoDTO pago = sorteo(20, "5.00", 5);
        String token = "Bearer " + json(unirse(gratis.getId(), null, "Curioso", DISP_A), "$.token");

        mvc.perform(postJson("/api/boletos/comprar/" + pago.getId(), token, "{\"cantidad\":1}"))
                .andExpect(status().isForbidden());
        mvc.perform(conToken(get("/api/cuenta"), token)).andExpect(status().isForbidden());
        mvc.perform(conToken(get("/api/admin/en-vivo"), token)).andExpect(status().isForbidden());
        // Pero sí ve sus números
        mvc.perform(conToken(get("/api/boletos/mis-boletos"), token)).andExpect(status().isOk());
        // Y no puede iniciar sesión con contraseña (no tiene)
        String correo = jdbc.queryForObject("SELECT correo FROM usuarios WHERE rol='INVITADO'", String.class);
        mvc.perform(postJson("/api/auth/login", null, "{\"correo\":\"" + correo + "\",\"password\":\"!invitado\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unaSalaDePagoNoAceptaEntradasGratisYViceversa() throws Exception {
        admin();
        SorteoDTO pago = sorteo(20, "5.00", 5);
        assertThat(unirse(pago.getId(), null, "Listo", DISP_A).getResponse().getStatus()).isEqualTo(409);
        SorteoDTO gratis = salaGratis(20);
        Usuario cli = cliente("cli@test.com");
        mvc.perform(postJson("/api/boletos/comprar/" + gratis.getId(), bearer(cli), "{\"cantidad\":1}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void unClienteConCuentaEntraConSuNombreAbreviado() throws Exception {
        admin();
        SorteoDTO s = salaGratis(20);
        Usuario cli = cliente("ana@test.com");
        MvcResult r = unirse(s.getId(), bearer(cli), null, DISP_A);
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat((Boolean) json(r, "$.invitado")).isFalse();
        mvc.perform(get("/api/sorteos/" + s.getId() + "/sala"))
                .andExpect(jsonPath("$.gotas[0].nombre").value("Ana M."));
    }

    @Test
    void salaCerradaYSalaLlena() throws Exception {
        admin();
        SorteoDTO s = salaGratis(2);
        assertThat(unirse(s.getId(), null, "Uno", "disp-cerrada-000001").getResponse().getStatus()).isEqualTo(200);
        assertThat(unirse(s.getId(), null, "Dos", "disp-cerrada-000002").getResponse().getStatus()).isEqualTo(200);
        MvcResult llena = unirse(s.getId(), null, "Tres", "disp-cerrada-000003");
        assertThat(llena.getResponse().getStatus()).isEqualTo(409);
        assertThat(llena.getResponse().getContentAsString()).contains("llena");

        SorteoDTO otra = salaGratis(10);
        unirse(otra.getId(), null, "Uno", "disp-cerrada-000001");
        sorteoService.cerrar(otra.getId(), "admin@test.com");
        MvcResult tarde = unirse(otra.getId(), null, "Tarde", "disp-cerrada-000009");
        assertThat(tarde.getResponse().getStatus()).isEqualTo(409);
        assertThat(tarde.getResponse().getContentAsString()).contains("cerraron");
    }

    @Test
    void codigoCortoLlevaALaSala() throws Exception {
        admin();
        SorteoDTO s = salaGratis(20);
        mvc.perform(get("/api/codigo/" + s.getCodigo().toLowerCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(s.getId()));
        mvc.perform(get("/api/codigo/NOEXISTE")).andExpect(status().isNotFound());
    }

    @Test
    void duplicarCreaUnaSalaNuevaConOtroCodigo() throws Exception {
        admin();
        SorteoDTO s = salaGratis(30);
        unirse(s.getId(), null, "Uno", DISP_A);
        MvcResult r = mvc.perform(conToken(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/sorteos/" + s.getId() + "/duplicar"), tokenAdmin()))
                .andExpect(status().isCreated()).andReturn();
        int nuevo = json(r, "$.id");
        assertThat((long) nuevo).isNotEqualTo(s.getId());
        assertThat((String) json(r, "$.codigo")).isNotEqualTo(s.getCodigo());
        assertThat((String) json(r, "$.acceso")).isEqualTo("GRATIS");
        assertThat((Integer) json(r, "$.vendidos")).isZero();
    }

    @Test
    void ajustesDeLaTransmision() throws Exception {
        admin();
        SorteoDTO s = salaGratis(20);
        mvc.perform(get("/api/en-vivo")).andExpect(status().isOk())
                .andExpect(jsonPath("$.qrVisible").value(true))
                .andExpect(jsonPath("$.tema").value("AUTO"))
                .andExpect(jsonPath("$.pagosAutomaticos").value(false));

        mvc.perform(conToken(put("/api/admin/en-vivo"), tokenAdmin()).contentType("application/json")
                        .content("{\"sorteoEnAntena\":" + s.getId() + ",\"qrVisible\":false,\"tema\":\"NAVIDAD\",\"urlPublica\":\"https://demo.trycloudflare.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sorteoEnAntena").value(s.getId()))
                .andExpect(jsonPath("$.qrVisible").value(false))
                .andExpect(jsonPath("$.tema").value("NAVIDAD"));
        mvc.perform(get("/api/en-vivo")).andExpect(jsonPath("$.sorteoEnAntena").value(s.getId()))
                .andExpect(jsonPath("$.urlPublica").value("https://demo.trycloudflare.com"));

        // Los pagos automáticos no se encienden sin proveedor verificado
        mvc.perform(conToken(put("/api/admin/en-vivo"), tokenAdmin()).contentType("application/json")
                        .content("{\"pagosAutomaticos\":true}"))
                .andExpect(status().isBadRequest());
        // Ni un tema inventado, ni una URL peligrosa
        mvc.perform(conToken(put("/api/admin/en-vivo"), tokenAdmin()).contentType("application/json")
                        .content("{\"tema\":\"PIRATAS\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(conToken(put("/api/admin/en-vivo"), tokenAdmin()).contentType("application/json")
                        .content("{\"urlPublica\":\"javascript:alert(1)\"}"))
                .andExpect(status().isBadRequest());
        // Un cliente no puede tocar la transmisión
        mvc.perform(conToken(put("/api/admin/en-vivo"), bearer(cliente("x@test.com"))).contentType("application/json")
                        .content("{\"pausa\":true}"))
                .andExpect(status().isForbidden());

        // Apagar las salas gratuitas detiene las entradas
        mvc.perform(conToken(put("/api/admin/en-vivo"), tokenAdmin()).contentType("application/json")
                        .content("{\"salasGratis\":false}"))
                .andExpect(status().isOk());
        assertThat(unirse(s.getId(), null, "Luego", DISP_A).getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    void laSalaGratisSeCierraSolaASuHora() throws Exception {
        admin();
        SorteoDTO s = salaGratis(20);
        unirse(s.getId(), null, "Puntual", DISP_A);
        SorteoDTO vacia = salaGratis(20);
        jdbc.update("UPDATE sorteos SET fecha_sorteo = now() - interval '1 minute' WHERE id IN (?, ?)", s.getId(), vacia.getId());

        // En emergencia no se cierra nada
        jdbc.update("UPDATE ajustes SET emergencia = true");
        ajustesService.olvidar();
        assertThat(tarea.cerrarProgramadas()).isZero();

        jdbc.update("UPDATE ajustes SET emergencia = false");
        ajustesService.olvidar();
        assertThat(tarea.cerrarProgramadas()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT estado FROM sorteos WHERE id=?", String.class, s.getId())).isEqualTo("CERRADO");
        // La sala sin nadie sigue abierta: no se sortea entre cero personas
        assertThat(jdbc.queryForObject("SELECT estado FROM sorteos WHERE id=?", String.class, vacia.getId())).isEqualTo("ACTIVO");
    }

    @Test
    void laSalaNoReenviaLaListaSiNoCambio() throws Exception {
        admin();
        SorteoDTO s = salaGratis(20);
        unirse(s.getId(), null, "Uno", DISP_A);
        MvcResult r = mvc.perform(get("/api/sorteos/" + s.getId() + "/sala")).andReturn();
        String version = json(r, "$.listaVersion");
        assertThat(version).isNotBlank();
        mvc.perform(get("/api/sorteos/" + s.getId() + "/sala").param("lista", version))
                .andExpect(jsonPath("$.listaVersion").value(version))
                .andExpect(jsonPath("$.gotas").doesNotExist());
    }
}
