package com.lecherazo.sorteosapi.verificable;

import com.lecherazo.sorteosapi.exception.ServicioNoDisponible;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** El cliente del faro contra servidores HTTP locales que simulan a drand. */
class ClienteFaroDrandTest {

    private final List<HttpServer> servidores = new ArrayList<>();

    @AfterEach
    void apagar() {
        servidores.forEach(s -> s.stop(0));
    }

    private static final long RONDA = 777;
    private static final String FIRMA = "ab".repeat(48);

    private static String cuerpo(long ronda, String firma, String aleatoriedad) {
        return "{\"round\":" + ronda + ",\"randomness\":\"" + aleatoriedad + "\",\"signature\":\"" + firma + "\"}";
    }

    /** Levanta un servidor que responde con el estado y cuerpo dados en la ruta del faro. */
    private String servidor(int estado, String cuerpo) throws Exception {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/" + AlgoritmoLecherazos.CADENA_FARO + "/public/" + RONDA, ex -> {
            byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(estado, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        s.start();
        servidores.add(s);
        return "http://127.0.0.1:" + s.getAddress().getPort();
    }

    private ClienteFaroDrand cliente(String... endpoints) {
        return new ClienteFaroDrand(List.of(endpoints), Duration.ofSeconds(2));
    }

    private String buena() {
        return cuerpo(RONDA, FIRMA, AlgoritmoLecherazos.aleatoriedadDeFirma(FIRMA));
    }

    @Test
    void dosEndpointsQueCoincidenSeAceptan() throws Exception {
        ValorFaro v = cliente(servidor(200, buena()), servidor(200, buena())).obtener(RONDA);
        assertEquals(FIRMA, v.firma());
        assertEquals(AlgoritmoLecherazos.aleatoriedadDeFirma(FIRMA), v.aleatoriedad());
        assertEquals(RONDA, v.ronda());
    }

    @Test
    void siSoloUnoRespondeSeAceptaSiSha256CuadraConLaFirma() throws Exception {
        ValorFaro v = cliente(servidor(404, "{}"), servidor(200, buena()), "http://127.0.0.1:1").obtener(RONDA);
        assertEquals(FIRMA, v.firma());
    }

    @Test
    void unEndpointConAleatoriedadQueNoCuadraSeDescartaYSiEsElUnicoFalla() throws Exception {
        String falsa = cuerpo(RONDA, FIRMA, "00".repeat(32));
        assertThrows(ServicioNoDisponible.class, () -> cliente(servidor(200, falsa)).obtener(RONDA));
        // con otro bueno, se usa el bueno
        assertEquals(FIRMA, cliente(servidor(200, falsa), servidor(200, buena())).obtener(RONDA).firma());
    }

    @Test
    void dosEndpointsQueSeContradicenNoSortean() throws Exception {
        String otraFirma = "cd".repeat(48);
        String distinta = cuerpo(RONDA, otraFirma, AlgoritmoLecherazos.aleatoriedadDeFirma(otraFirma));
        ServicioNoDisponible ex = assertThrows(ServicioNoDisponible.class,
                () -> cliente(servidor(200, buena()), servidor(200, distinta)).obtener(RONDA));
        assertTrue(ex.getMessage().contains("distintos"), ex.getMessage());
    }

    @Test
    void rondaEquivocadaOCaidosTodosFalla() throws Exception {
        String otraRonda = cuerpo(RONDA + 1, FIRMA, AlgoritmoLecherazos.aleatoriedadDeFirma(FIRMA));
        assertThrows(ServicioNoDisponible.class, () -> cliente(servidor(200, otraRonda)).obtener(RONDA));
        assertThrows(ServicioNoDisponible.class, () -> cliente("http://127.0.0.1:1", "http://127.0.0.1:2").obtener(RONDA));
        assertThrows(ServicioNoDisponible.class, () -> cliente(servidor(200, "no es json")).obtener(RONDA));
    }
}
