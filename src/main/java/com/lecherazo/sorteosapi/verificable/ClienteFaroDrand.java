package com.lecherazo.sorteosapi.verificable;

import com.lecherazo.sorteosapi.exception.ServicioNoDisponible;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Cliente del faro drand (red quicknet). Consulta varios endpoints a la vez:
 * <ul>
 *   <li>cada respuesta debe ser de la ronda pedida y cumplir {@code aleatoriedad = sha256(firma)};</li>
 *   <li>si responden dos o más y se contradicen, no se acepta ninguno (error);</li>
 *   <li>si solo responde uno, se acepta tras esa comprobación (la firma BLS la verifica el navegador).</li>
 * </ul>
 */
@Component
public class ClienteFaroDrand implements ClienteFaro {

    private static final Logger log = LoggerFactory.getLogger(ClienteFaroDrand.class);
    private static final Pattern HEX = Pattern.compile("^[0-9a-f]+$");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final List<String> endpoints;
    private final Duration timeoutPeticion;
    private final HttpClient http;

    @Autowired
    public ClienteFaroDrand(
            @Value("${app.faro.endpoints:https://api.drand.sh,https://api2.drand.sh,https://drand.cloudflare.com}") List<String> endpoints,
            @Value("${app.faro.timeout-segundos:5}") int timeoutSegundos) {
        this(endpoints, Duration.ofSeconds(timeoutSegundos));
    }

    public ClienteFaroDrand(List<String> endpoints, Duration timeoutPeticion) {
        this.endpoints = endpoints.stream().map(String::trim).filter(e -> !e.isEmpty())
                .map(e -> e.endsWith("/") ? e.substring(0, e.length() - 1) : e).toList();
        this.timeoutPeticion = timeoutPeticion;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    }

    @Override
    public ValorFaro obtener(long ronda) {
        List<CompletableFuture<Optional<ValorFaro>>> consultas = endpoints.stream()
                .map(e -> consultar(e, ronda)).toList();

        List<ValorFaro> validos = consultas.stream()
                .map(f -> {
                    try {
                        return f.get(timeoutPeticion.toMillis() + 2000, TimeUnit.MILLISECONDS);
                    } catch (Exception e) {
                        f.cancel(true);
                        return Optional.<ValorFaro>empty();
                    }
                })
                .flatMap(Optional::stream)
                .toList();

        if (validos.isEmpty()) {
            throw new ServicioNoDisponible("No se pudo obtener la señal del faro para la ronda " + ronda
                    + ". Se reintentará en unos segundos");
        }
        ValorFaro primero = validos.get(0);
        for (ValorFaro otro : validos) {
            if (!otro.firma().equals(primero.firma()) || !otro.aleatoriedad().equals(primero.aleatoriedad())) {
                log.error("Los endpoints del faro se contradicen en la ronda {}: no se sortea", ronda);
                throw new ServicioNoDisponible("Los servidores del faro devuelven valores distintos para la ronda "
                        + ronda + ". No se realiza el sorteo");
            }
        }
        if (validos.size() == 1 && endpoints.size() > 1) {
            log.warn("Solo un endpoint del faro respondió para la ronda {}; se acepta tras comprobar sha256(firma)", ronda);
        }
        return primero;
    }

    private CompletableFuture<Optional<ValorFaro>> consultar(String endpoint, long ronda) {
        HttpRequest peticion = HttpRequest.newBuilder(
                        URI.create(endpoint + "/" + AlgoritmoLecherazos.CADENA_FARO + "/public/" + ronda))
                .timeout(timeoutPeticion)
                .header("Accept", "application/json")
                .GET().build();
        return http.sendAsync(peticion, HttpResponse.BodyHandlers.ofString())
                .thenApply(r -> {
                    if (r.statusCode() != 200) {
                        log.info("Faro {} respondió HTTP {} para la ronda {}", endpoint, r.statusCode(), ronda);
                        return Optional.<ValorFaro>empty();
                    }
                    return interpretar(endpoint, ronda, r.body());
                })
                .exceptionally(e -> {
                    log.info("Faro {} no disponible para la ronda {}: {}", endpoint, ronda, e.getMessage());
                    return Optional.empty();
                });
    }

    private Optional<ValorFaro> interpretar(String endpoint, long ronda, String cuerpo) {
        try {
            JsonNode json = JSON.readTree(cuerpo);
            long rondaRespuesta = json.path("round").asLong(-1);
            String aleatoriedad = json.path("randomness").asString("");
            String firma = json.path("signature").asString("");
            if (rondaRespuesta != ronda || !HEX.matcher(aleatoriedad).matches() || !HEX.matcher(firma).matches()
                    || firma.length() % 2 != 0) {
                log.warn("Faro {}: respuesta inválida para la ronda {}", endpoint, ronda);
                return Optional.empty();
            }
            if (!AlgoritmoLecherazos.aleatoriedadDeFirma(firma).equals(aleatoriedad)) {
                log.warn("Faro {}: la aleatoriedad no es sha256(firma) en la ronda {}", endpoint, ronda);
                return Optional.empty();
            }
            return Optional.of(new ValorFaro(ronda, aleatoriedad, firma));
        } catch (Exception e) {
            log.warn("Faro {}: no se pudo interpretar la respuesta: {}", endpoint, e.getMessage());
            return Optional.empty();
        }
    }
}
