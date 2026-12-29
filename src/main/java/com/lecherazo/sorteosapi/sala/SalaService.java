package com.lecherazo.sorteosapi.sala;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.service.ConteosSorteo;
import com.lecherazo.sorteosapi.service.SorteoService;
import com.lecherazo.sorteosapi.verificable.AlgoritmoLecherazos;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Arma la sala en vivo. Los nombres de una sala de pago solo se muestran con la lista ya sellada y
 * abreviados; en una sala gratuita, los alias se ven desde que la persona entra (para eso los eligió).
 * El estado se guarda un segundo: con cientos de pantallas, la base recibe una consulta por segundo.
 */
@Service
public class SalaService {

    /** La función empieza 3 s después de calcular el resultado: da tiempo a que todos lo reciban. */
    public static final long ESPERA_FUNCION_MS = 3_000;
    static final int MAX_GOTAS = 400;
    static final int MAX_NUEVOS = 8;
    private static final long VIGENCIA_MS = 1_000;
    private static final int MAX_EN_CACHE = 300;

    private record Guardada(SalaDTO sala, long hasta) {
    }

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final SorteoService sorteoService;
    private final SalaEnVivo enVivo;
    private final Clock reloj;
    private final ConteosSorteo conteos;
    private final Map<Long, Guardada> cache = new ConcurrentHashMap<>();
    /** Un candado por sala: cuando vence la copia, solo una petición la rearma y las demás esperan. */
    private final Map<Long, Object> candados = new ConcurrentHashMap<>();
    private org.springframework.transaction.support.TransactionTemplate lectura;

    @org.springframework.beans.factory.annotation.Autowired
    void transacciones(org.springframework.transaction.PlatformTransactionManager gestor) {
        this.lectura = new org.springframework.transaction.support.TransactionTemplate(gestor);
        this.lectura.setReadOnly(true);
    }

    public SalaService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                       SorteoService sorteoService, SalaEnVivo enVivo, Clock reloj, ConteosSorteo conteos) {
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.sorteoService = sorteoService;
        this.enVivo = enVivo;
        this.reloj = reloj;
        this.conteos = conteos;
    }

    /** @param listaQueTiene la {@code listaVersion} que ya tiene el navegador: si no cambió, no se reenvían las gotas */
    // Sin transacción aquí a propósito: si la sala sale de memoria no se toca la base de datos
    // (con cientos de personas mirando, abrir una transacción por petición agotaba las conexiones).
    public SalaDTO sala(Long id, String visitante, String listaQueTiene) {
        long ahora = reloj.millis();
        SalaDTO base = vigente(id, ahora);
        if (base == null) {
            synchronized (candados.computeIfAbsent(id, k -> new Object())) {
                ahora = reloj.millis();
                base = vigente(id, ahora);
                if (base == null) {
                    base = lectura.execute(t -> armar(id));
                    if (cache.size() >= MAX_EN_CACHE) {
                        cache.clear();
                        candados.clear();
                    }
                    cache.put(id, new Guardada(base, ahora + VIGENCIA_MS));
                }
            }
        }
        boolean igual = listaQueTiene != null && Objects.equals(listaQueTiene, base.listaVersion());
        return base.conVivo(ahora, igual, enVivo.latido(id, visitante), enVivo.recientes(id));
    }

    private SalaDTO vigente(Long id, long ahora) {
        Guardada g = cache.get(id);
        return g != null && ahora < g.hasta() ? g.sala() : null;
    }

    private SalaDTO armar(Long id) {
        Sorteo s = sorteoRepository.buscarConGanador(id)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + id));
        boolean gratis = s.getAcceso() == Sorteo.Acceso.GRATIS;
        boolean sellada = (s.getEstado() == Sorteo.Estado.CERRADO || s.getEstado() == Sorteo.Estado.FINALIZADO)
                && s.getHashParticipantes() != null;
        boolean visible = sellada || gratis && s.getEstado() == Sorteo.Estado.ACTIVO;

        List<SalaDTO.Gota> gotas = new ArrayList<>();
        int personas = 0;
        int numeros = 0;
        if (visible) {
            for (Object[] fila : boletoRepository.participantesPorPersona(s.getId())) {
                int cantidad = ((Number) fila[2]).intValue();
                personas++;
                numeros += cantidad;
                if (gotas.size() < MAX_GOTAS) {
                    String nombre = fila[3] == Usuario.Rol.INVITADO ? (String) fila[1] : SorteoDTO.abreviarNombre((String) fila[1]);
                    gotas.add(new SalaDTO.Gota(nombre != null ? nombre : "Participante", cantidad));
                }
            }
        }
        List<SalaDTO.Nuevo> nuevos = List.of();
        if (gratis && s.getEstado() == Sorteo.Estado.ACTIVO) {
            nuevos = boletoRepository.ultimosVendidos(s.getId(), PageRequest.of(0, MAX_NUEVOS)).stream()
                    .map(b -> new SalaDTO.Nuevo(b.getId(), SorteoDTO.nombrePublico(b.getUsuario()), b.getNumero()))
                    .toList();
        }
        // La lista sellada no cambia; la abierta solo crece (en una sala gratuita nadie sale)
        String version = sellada ? s.getHashParticipantes().substring(0, 16)
                : visible ? "n" + numeros + "-" + nuevos.stream().mapToLong(SalaDTO.Nuevo::id).max().orElse(0) : "0";

        Long rondaMs = s.getRondaFaro() != null
                ? AlgoritmoLecherazos.instanteDeRonda(s.getRondaFaro()).toEpochMilli() : null;
        Long inicio = s.getEstado() == Sorteo.Estado.FINALIZADO && s.getFechaRealizado() != null
                ? ms(s.getFechaRealizado()) + ESPERA_FUNCION_MS : null;
        Long cierre = s.getEstado() == Sorteo.Estado.ACTIVO && s.getFechaSorteo() != null ? ms(s.getFechaSorteo()) : null;

        return new SalaDTO(s.getId(), s.getTitulo(), s.getPremio(), s.getImagenUrl(), s.getModalidad().name(),
                s.getAcceso().name(), s.getCodigo(), s.getEstado().name(), s.getCantidadGanadores(), s.getSuplentes(),
                s.getTotalNumeros(), conteos.de(s.getId()).vendidos(), 0, cierre, s.getRondaFaro(), rondaMs, inicio,
                personas, numeros, version, List.copyOf(gotas), nuevos, sorteoService.resultadosPublicos(s), 0, List.of(),
                s.listaPremiosPuestos(), s.getYapas(), s.getPremioYapa(), Boolean.TRUE.equals(s.getYapaRevelada()),
                sorteoService.yapaPublica(s));
    }

    private long ms(LocalDateTime t) {
        return t.atZone(reloj.getZone()).toInstant().toEpochMilli();
    }

    public void reaccionar(Long id, String tipo) {
        if (!sorteoRepository.existsById(id)) {
            throw new NoEncontrado("Sorteo no encontrado con id " + id);
        }
        enVivo.reaccionar(id, tipo);
    }

    /** Solo para pruebas. */
    public void reiniciar() {
        cache.clear();
        enVivo.reiniciar();
    }

    /** Tras un cambio importante (cierre, resultado), la sala se rearma en la siguiente lectura. */
    public void olvidar(Long id) {
        cache.remove(id);
    }

    @org.springframework.transaction.event.TransactionalEventListener(fallbackExecution = true)
    public void alCambiar(SorteoCambiado e) {
        olvidar(e.sorteoId());
    }
}
