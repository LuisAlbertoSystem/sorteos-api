package com.lecherazo.sorteosapi.verificable;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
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

    public SorteoVerificableService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                                    ClienteFaro faro, AuditoriaService auditoriaService, EmailService emailService,
                                    ConteosSorteo conteos, Clock reloj, PlatformTransactionManager gestor) {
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
        String hash = AlgoritmoLecherazos.hashParticipantes(id, numeros);
        if (!hash.equals(sorteo.getHashParticipantes())) {
            throw new Conflicto("La lista de participantes cambió después del cierre: no se puede sortear");
        }

        var resultado = AlgoritmoLecherazos.derivarGanador(id, hash, valor.ronda(), valor.aleatoriedad(), numeros.size());
        int numeroGanador = numeros.get(resultado.indice());
        Boleto boleto = boletoRepository.buscarConUsuario(id, numeroGanador)
                .orElseThrow(() -> new IllegalStateException("El número ganador " + numeroGanador + " no tiene comprador"));

        sorteo.setAleatoriedad(valor.aleatoriedad());
        sorteo.setFirma(valor.firma());
        sorteo.setIntentos(resultado.intentos());
        sorteo.setIndiceGanador(resultado.indice());
        sorteo.setNumeroGanador(numeroGanador);
        sorteo.setGanador(boleto.getUsuario());
        sorteo.setMetodo(Sorteo.Metodo.VERIFICABLE);
        sorteo.setEstado(Sorteo.Estado.FINALIZADO);
        Sorteo guardado = sorteoRepository.save(sorteo);

        String cuerpo = "¡Felicidades " + boleto.getUsuario().getNombre() + "!\n\n" +
                "Ganaste el sorteo \"" + sorteo.getTitulo() + "\" con el número " + numeroGanador + ".\n\n" +
                "El sorteo es verificable: cualquiera puede recalcularlo en la página del sorteo.\n" +
                "Nos pondremos en contacto contigo pronto para coordinar la entrega de tu premio.";
        emailService.enviar(boleto.getUsuario().getCorreo(), "¡Ganaste el sorteo " + sorteo.getTitulo() + "!", cuerpo);

        auditoriaService.registrar(actor, "SORTEO_REALIZADO", id + " " + sorteo.getTitulo() + " ronda " + valor.ronda()
                + " ganador nº " + numeroGanador + " (índice " + resultado.indice() + ", intentos " + resultado.intentos() + ")");
        return SorteoDTO.fromEntity(guardado, conteos.de(id));
    }
}
