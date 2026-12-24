package com.lecherazo.sorteosapi.verificable;

import com.lecherazo.sorteosapi.exception.ApiException;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.envivo.AjustesService;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.service.SorteoService;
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
    private SorteoService sorteoService;
    private BoletoRepository boletoRepository;
    private AjustesService ajustes;

    /** Para el cierre programado de las salas gratuitas (inyección por setter: evita un ciclo). */
    @org.springframework.beans.factory.annotation.Autowired
    void cierres(SorteoService sorteoService, BoletoRepository boletoRepository, AjustesService ajustes) {
        this.sorteoService = sorteoService;
        this.boletoRepository = boletoRepository;
        this.ajustes = ajustes;
    }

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
            cerrarProgramadas();
            sortearPendientes();
        }
    }

    /**
     * Cierra las salas gratuitas cuya hora programada ya llegó (si tienen participantes). En modo
     * emergencia no cierra ninguna: el anfitrión decide cuándo seguir.
     */
    public int cerrarProgramadas() {
        int hechos = 0;
        try {
            if (sorteoService == null || ajustes.publico().emergencia()) {
                return 0;
            }
            for (Sorteo s : sorteoRepository.gratisPorCerrar(java.time.LocalDateTime.now(reloj))) {
                if (boletoRepository.numerosVendidos(s.getId()).isEmpty()) {
                    continue;
                }
                try {
                    sorteoService.cerrar(s.getId(), ACTOR);
                    hechos++;
                    log.info("Sala gratuita {} cerrada a su hora programada", s.getId());
                } catch (Exception e) {
                    log.warn("No se pudo cerrar la sala {}: {}", s.getId(), e.getMessage());
                }
            }
        } catch (Exception e) {
            log.error("Falló el cierre programado", e);
        }
        return hechos;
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
