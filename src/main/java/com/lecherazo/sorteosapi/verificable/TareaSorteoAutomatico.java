package com.lecherazo.sorteosapi.verificable;

import com.lecherazo.sorteosapi.exception.ApiException;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/**
 * Cada 5 segundos (para que la función en vivo empiece pronto) sortea sola los sorteos CERRADOS
 * cuya ronda del faro ya se emitió. Tolera fallos de red: si algo sale mal solo lo registra y vuelve
 * a intentarlo en la siguiente pasada.
 */
@Component
public class TareaSorteoAutomatico {

    private static final Logger log = LoggerFactory.getLogger(TareaSorteoAutomatico.class);
    static final String ACTOR = "sistema";

    private final SorteoRepository sorteoRepository;
    private final SorteoVerificableService servicio;
    private final Clock reloj;
    private final boolean habilitada;

    public TareaSorteoAutomatico(SorteoRepository sorteoRepository, SorteoVerificableService servicio, Clock reloj,
                                 @Value("${app.sorteo.automatico:true}") boolean habilitada) {
        this.sorteoRepository = sorteoRepository;
        this.servicio = servicio;
        this.reloj = reloj;
        this.habilitada = habilitada;
    }

    @Scheduled(fixedDelay = 5_000, initialDelay = 30_000)
    public void tarea() {
        if (habilitada) {
            sortearPendientes();
        }
    }

    /** Devuelve cuántos sorteos realizó en esta pasada. */
    public int sortearPendientes() {
        int hechos = 0;
        try {
            Instant ahora = reloj.instant();
            for (Sorteo s : sorteoRepository.buscarCerrados()) {
                if (AlgoritmoLecherazos.instanteDeRonda(s.getRondaFaro()).isAfter(ahora)) {
                    continue;
                }
                try {
                    servicio.sortear(s.getId(), ACTOR);
                    hechos++;
                    log.info("Sorteo {} realizado automáticamente", s.getId());
                } catch (Conflicto e) {
                    log.debug("Sorteo {} no se sortea ahora: {}", s.getId(), e.getMessage());
                } catch (ApiException e) {
                    log.warn("Sorteo {} pendiente, se reintentará: {}", s.getId(), e.getMessage());
                } catch (Exception e) {
                    log.error("Error sorteando el sorteo {}; se reintentará", s.getId(), e);
                }
            }
        } catch (Exception e) {
            log.error("Falló la tarea de sorteo automático", e);
        }
        return hechos;
    }
}
