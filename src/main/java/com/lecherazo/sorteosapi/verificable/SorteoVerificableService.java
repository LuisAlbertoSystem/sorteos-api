package com.lecherazo.sorteosapi.verificable;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.ResultadoSorteo;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.ResultadoSorteoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.service.AuditoriaService;
import com.lecherazo.sorteosapi.service.ConteosSorteo;
import com.lecherazo.sorteosapi.service.EmailService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Ejecuta el sorteo verificable de un sorteo CERRADO. La consulta al faro (red) se hace FUERA de
 * cualquier transacción; solo el guardado del resultado va dentro, con el sorteo bloqueado.
 */
@Service
public class SorteoVerificableService {

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final ClienteFaro faro;
    private final AuditoriaService auditoriaService;
    private final EmailService emailService;
    private final ConteosSorteo conteos;
    private final Clock reloj;
    private final TransactionTemplate transaccion;
    private final ResultadoSorteoRepository resultadoRepository;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.context.ApplicationEventPublisher eventos;

    public SorteoVerificableService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                                    ClienteFaro faro, AuditoriaService auditoriaService, EmailService emailService,
                                    ConteosSorteo conteos, Clock reloj, PlatformTransactionManager gestor,
                                    ResultadoSorteoRepository resultadoRepository) {
        this.resultadoRepository = resultadoRepository;
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.faro = faro;
        this.auditoriaService = auditoriaService;
        this.emailService = emailService;
        this.conteos = conteos;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(gestor);
    }

    /** @param actor correo del administrador, o «sistema» si lo dispara la tarea programada */
    public SorteoDTO sortear(Long id, String actor) {
        Sorteo previo = sorteoRepository.findById(id)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + id));
        if (previo.getEstado() != Sorteo.Estado.CERRADO || previo.getRondaFaro() == null) {
            throw new Conflicto("Solo se pueden sortear sorteos cerrados");
        }
        long ronda = previo.getRondaFaro();
        Instant emision = AlgoritmoLecherazos.instanteDeRonda(ronda);
        Instant ahora = reloj.instant();
        if (ahora.isBefore(emision)) {
            long segundos = (Duration.between(ahora, emision).toMillis() + 999) / 1000;
            throw new Conflicto("La señal del faro llega en " + segundos + " s");
        }

        ValorFaro valor = faro.obtener(ronda); // red: sin transacción abierta

        return transaccion.execute(status -> aplicar(id, valor, actor));
    }

    private SorteoDTO aplicar(Long id, ValorFaro valor, String actor) {
        Sorteo sorteo = sorteoRepository.buscarConBloqueoExclusivo(id)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + id));
        if (sorteo.getEstado() != Sorteo.Estado.CERRADO) {
            throw new Conflicto("Este sorteo ya fue sorteado o cancelado");
        }
        if (valor.ronda() != sorteo.getRondaFaro()) {
            throw new Conflicto("El valor del faro no corresponde a la ronda del sorteo");
        }

        List<Integer> numeros = boletoRepository.numerosVendidos(id);
        boolean v2 = AlgoritmoLecherazos.NOMBRE_V2.equals(sorteo.getAlgoritmo());
        String hash = v2 ? AlgoritmoLecherazos.hashParticipantesV2(id, numeros)
                : AlgoritmoLecherazos.hashParticipantes(id, numeros);
        if (!hash.equals(sorteo.getHashParticipantes())) {
            throw new Conflicto("La lista de participantes cambió después del cierre: no se puede sortear");
        }
        sorteo.setAleatoriedad(valor.aleatoriedad());
        sorteo.setFirma(valor.firma());
        sorteo.setFechaRealizado(LocalDateTime.now(reloj));
        if (v2) {
            return aplicarPosiciones(sorteo, numeros, hash, valor, actor);
        }

        var resultado = AlgoritmoLecherazos.derivarGanador(id, hash, valor.ronda(), valor.aleatoriedad(), numeros.size());
        int numeroGanador = numeros.get(resultado.indice());
        Boleto boleto = boletoRepository.buscarConUsuario(id, numeroGanador)
                .orElseThrow(() -> new IllegalStateException("El número ganador " + numeroGanador + " no tiene comprador"));

        sorteo.setIntentos(resultado.intentos());
        sorteo.setIndiceGanador(resultado.indice());
        sorteo.setNumeroGanador(numeroGanador);
        sorteo.setGanador(boleto.getUsuario());
        sorteo.setMetodo(Sorteo.Metodo.VERIFICABLE);
        sorteo.setEstado(Sorteo.Estado.FINALIZADO);
        Sorteo guardado = sorteoRepository.save(sorteo);
        if (eventos != null) {
            eventos.publishEvent(new com.lecherazo.sorteosapi.sala.SorteoCambiado(guardado.getId()));
        }

        String cuerpo = "¡Felicidades " + boleto.getUsuario().getNombre() + "!\n\n" +
                "Ganaste el sorteo \"" + sorteo.getTitulo() + "\" con el número " + numeroGanador + ".\n\n" +
                "El sorteo es verificable: cualquiera puede recalcularlo en la página del sorteo.\n" +
                "Nos pondremos en contacto contigo pronto para coordinar la entrega de tu premio.";
        emailService.enviar(boleto.getUsuario().getCorreo(), "¡Ganaste el sorteo " + sorteo.getTitulo() + "!", cuerpo);

        auditoriaService.registrar(actor, "SORTEO_REALIZADO", id + " " + sorteo.getTitulo() + " ronda " + valor.ronda()
                + " ganador nº " + numeroGanador + " (índice " + resultado.indice() + ", intentos " + resultado.intentos() + ")");
        return SorteoDTO.fromEntity(guardado, conteos.de(id));
    }

    /**
     * Revela la Yapa al final de la transmisión. No se sortea nada nuevo: sus posiciones salieron
     * del mismo cálculo verificable al cerrar (después de los suplentes) y solo estaban ocultas.
     */
    public SorteoDTO revelarYapa(Long id, String actor) {
        return transaccion.execute(estado -> {
            Sorteo s = sorteoRepository.bloquearParaCambiar(id)
                    .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + id));
            if (s.getEstado() != Sorteo.Estado.FINALIZADO) {
                throw new Conflicto("La Yapa se revela cuando el sorteo ya tiene resultado");
            }
            if (s.getYapas() == null || s.getYapas() < 1) {
                throw new Conflicto("Esta sala no tiene Yapa");
            }
            if (Boolean.TRUE.equals(s.getYapaRevelada())) {
                return SorteoDTO.fromEntity(s, conteos.de(id));
            }
            int fin = s.getCantidadGanadores() + s.getSuplentes();
            List<ResultadoSorteo> yapa = resultadoRepository.delSorteo(id).stream()
                    .filter(r -> r.getPosicion() > fin).toList();
            if (yapa.isEmpty()) {
                throw new Conflicto("No hubo participantes suficientes para la Yapa");
            }
            s.setYapaRevelada(true);
            Sorteo guardado = sorteoRepository.save(s);
            if (eventos != null) {
                eventos.publishEvent(new com.lecherazo.sorteosapi.sala.SorteoCambiado(id));
            }
            for (ResultadoSorteo f : yapa) {
                emailService.enviar(f.getUsuario().getCorreo(), "¡Te llevaste la Yapa en " + s.getTitulo() + "!",
                        "Hola " + f.getUsuario().getNombre() + ",\n\n¡Felicidades! Tu número " + f.getNumero()
                        + " salió en la Yapa de \"" + s.getTitulo() + "\""
                        + (s.getPremioYapa() != null ? ": " + s.getPremioYapa() : "") + ".\n\n"
                        + "La Yapa salió del mismo sorteo verificable: puedes comprobarla en la página del sorteo.");
            }
            String detalle = yapa.stream().map(f -> f.getPosicion() + ":" + f.getNumero())
                    .collect(java.util.stream.Collectors.joining(", "));
            auditoriaService.registrar(actor, "YAPA_REVELADA", id + " " + s.getTitulo() + " posiciones " + detalle);
            return SorteoDTO.fromEntity(guardado, conteos.de(id));
        });
    }

    /**
     * lecherazos-v2: premios y suplentes en orden. Si se vendieron menos números que posiciones,
     * salen todos los que hay (primero los premios).
     */
    private SorteoDTO aplicarPosiciones(Sorteo sorteo, List<Integer> numeros, String hash, ValorFaro valor, String actor) {
        long id = sorteo.getId();
        int premios = sorteo.getCantidadGanadores();
        // Premios, luego suplentes y al final la Yapa: el mismo cálculo, más posiciones
        int sinYapa = premios + sorteo.getSuplentes();
        int total = Math.min(sinYapa + sorteo.getYapas(), numeros.size());
        List<AlgoritmoLecherazos.Posicion> posiciones = AlgoritmoLecherazos.derivarPosiciones(
                id, hash, valor.ronda(), valor.aleatoriedad(), numeros, total);

        List<ResultadoSorteo> filas = new ArrayList<>();
        for (AlgoritmoLecherazos.Posicion p : posiciones) {
            Boleto boleto = boletoRepository.buscarConUsuario(id, p.numero())
                    .orElseThrow(() -> new IllegalStateException("El número " + p.numero() + " no tiene comprador"));
            ResultadoSorteo fila = new ResultadoSorteo();
            fila.setSorteo(sorteo);
            fila.setPosicion(p.posicion());
            fila.setNumero(p.numero());
            fila.setUsuario(boleto.getUsuario());
            fila.setIndice(p.indice());
            fila.setIntentos(p.intentos());
            filas.add(fila);
        }
        resultadoRepository.saveAll(filas);

        // El primer premio queda también en los campos del ganador, como en el clásico
        ResultadoSorteo primero = filas.get(0);
        sorteo.setIntentos(primero.getIntentos());
        sorteo.setIndiceGanador(primero.getIndice());
        sorteo.setNumeroGanador(primero.getNumero());
        sorteo.setGanador(primero.getUsuario());
        sorteo.setMetodo(Sorteo.Metodo.VERIFICABLE);
        sorteo.setEstado(Sorteo.Estado.FINALIZADO);
        Sorteo guardado = sorteoRepository.save(sorteo);
        if (eventos != null) {
            eventos.publishEvent(new com.lecherazo.sorteosapi.sala.SorteoCambiado(guardado.getId()));
        }

        for (ResultadoSorteo f : filas) {
            if (f.getPosicion() > sinYapa) {
                continue; // la Yapa se avisa cuando el anfitrión la revela
            }
            boolean premio = f.getPosicion() <= premios;
            String asunto = premio ? "¡Ganaste en " + sorteo.getTitulo() + "!" : "Quedaste de suplente en " + sorteo.getTitulo();
            String cuerpo = "Hola " + f.getUsuario().getNombre() + ",\n\n" + (premio
                    ? "¡Felicidades! Tu número " + f.getNumero() + " salió en el puesto " + f.getPosicion()
                    + " de la Lluvia de nombres \"" + sorteo.getTitulo() + "\".\n\n"
                    + "Nos pondremos en contacto contigo pronto para coordinar la entrega de tu premio."
                    : "Tu número " + f.getNumero() + " salió como suplente n.º " + (f.getPosicion() - premios)
                    + " en \"" + sorteo.getTitulo() + "\". Si algún premio no se entrega, te avisaremos.")
                    + "\n\nEl sorteo es verificable: cualquiera puede recalcularlo en la página del sorteo.";
            emailService.enviar(f.getUsuario().getCorreo(), asunto, cuerpo);
        }

        String detalle = filas.stream().map(f -> f.getPosicion() + ":" + f.getNumero())
                .collect(java.util.stream.Collectors.joining(", "));
        auditoriaService.registrar(actor, "SORTEO_REALIZADO", id + " " + sorteo.getTitulo() + " ronda " + valor.ronda()
                + " (lecherazos-v2, " + premios + " premios) posiciones " + detalle);
        return SorteoDTO.fromEntity(guardado, conteos.de(id));
    }
}
