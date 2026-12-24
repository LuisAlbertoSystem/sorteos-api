package com.lecherazo.sorteosapi.sala;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.service.ConteosSorteo;
import com.lecherazo.sorteosapi.service.SorteoService;
import com.lecherazo.sorteosapi.verificable.AlgoritmoLecherazos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Arma la sala en vivo de un sorteo. Los nombres solo se muestran cuando la lista de participantes
 * ya está congelada (sorteo cerrado o terminado), y siempre abreviados.
 */
@Service
public class SalaService {

    /** La función empieza 3 s después de calcular el resultado: da tiempo a que todos lo reciban. */
    public static final long ESPERA_FUNCION_MS = 3_000;
    static final int MAX_GOTAS = 400;
    private static final int MAX_EN_CACHE = 200;

    private record Lista(String hash, int personas, int numeros, List<SalaDTO.Gota> gotas) {
    }

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final SorteoService sorteoService;
    private final SalaEnVivo enVivo;
    private final Clock reloj;
    private final ConteosSorteo conteos;
    /** La lista congelada no cambia: se arma una vez por sorteo y huella. */
    private final Map<Long, Lista> cache = new ConcurrentHashMap<>();

    public SalaService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                       SorteoService sorteoService, SalaEnVivo enVivo, Clock reloj, ConteosSorteo conteos) {
        this.conteos = conteos;
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.sorteoService = sorteoService;
        this.enVivo = enVivo;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public SalaDTO sala(Long id, String visitante) {
        Sorteo s = sorteoRepository.buscarConGanador(id)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + id));
        boolean congelada = (s.getEstado() == Sorteo.Estado.CERRADO || s.getEstado() == Sorteo.Estado.FINALIZADO)
                && s.getHashParticipantes() != null;
        Lista lista = congelada ? lista(s) : new Lista(null, 0, 0, List.of());

        Long rondaMs = s.getRondaFaro() != null
                ? AlgoritmoLecherazos.instanteDeRonda(s.getRondaFaro()).toEpochMilli() : null;
        Long inicio = s.getEstado() == Sorteo.Estado.FINALIZADO && s.getFechaRealizado() != null
                ? s.getFechaRealizado().atZone(reloj.getZone()).toInstant().toEpochMilli() + ESPERA_FUNCION_MS : null;

        return new SalaDTO(s.getId(), s.getTitulo(), s.getPremio(), s.getModalidad().name(), s.getEstado().name(),
                s.getCantidadGanadores(), s.getSuplentes(), s.getTotalNumeros(), conteos.de(s.getId()).vendidos(), reloj.millis(), s.getRondaFaro(), rondaMs, inicio,
                lista.personas(), lista.numeros(), lista.gotas(), sorteoService.resultadosPublicos(s),
                enVivo.latido(s.getId(), visitante), enVivo.recientes(s.getId()));
    }

    public void reaccionar(Long id, String tipo) {
        if (!sorteoRepository.existsById(id)) {
            throw new NoEncontrado("Sorteo no encontrado con id " + id);
        }
        enVivo.reaccionar(id, tipo);
    }

    private Lista lista(Sorteo s) {
        Lista previa = cache.get(s.getId());
        if (previa != null && previa.hash().equals(s.getHashParticipantes())) {
            return previa;
        }
        List<SalaDTO.Gota> gotas = new ArrayList<>();
        int personas = 0;
        int numeros = 0;
        for (Object[] fila : boletoRepository.participantesPorPersona(s.getId())) {
            int cantidad = ((Number) fila[2]).intValue();
            personas++;
            numeros += cantidad;
            if (gotas.size() < MAX_GOTAS) {
                String nombre = SorteoDTO.abreviarNombre((String) fila[1]);
                gotas.add(new SalaDTO.Gota(nombre != null ? nombre : "Participante", cantidad));
            }
        }
        Lista nueva = new Lista(s.getHashParticipantes(), personas, numeros, List.copyOf(gotas));
        if (cache.size() >= MAX_EN_CACHE) {
            cache.clear();
        }
        cache.put(s.getId(), nueva);
        return nueva;
    }

    /** Solo para pruebas. */
    public void reiniciar() {
        cache.clear();
        enVivo.reiniciar();
    }
}
