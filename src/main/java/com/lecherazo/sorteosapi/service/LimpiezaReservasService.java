package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Libera las reservas que pasaron el tiempo sin reportar el pago y avisa a cada persona una sola vez. */
@Service
public class LimpiezaReservasService {

    private static final Logger log = LoggerFactory.getLogger(LimpiezaReservasService.class);

    private final BoletoRepository boletoRepository;
    private final EmailService emailService;
    private final Clock reloj;
    private final int minutosExpiracion;

    public LimpiezaReservasService(BoletoRepository boletoRepository, EmailService emailService, Clock reloj,
                                   @Value("${app.reserva.minutos-expiracion:60}") int minutosExpiracion) {
        this.boletoRepository = boletoRepository;
        this.emailService = emailService;
        this.reloj = reloj;
        this.minutosExpiracion = minutosExpiracion;
    }

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private LimpiezaReservasService yo;

    @Scheduled(fixedRate = 5 * 60 * 1000, initialDelay = 60 * 1000) // cada 5 minutos
    public void tarea() {
        try {
            // Por el proxy (yo), no con this: así liberarReservasVencidas corre en su transacción.
            // Antes se llamaba directo y fallaba siempre al leer el nombre de la persona (sin sesión).
            yo.liberarReservasVencidas();
        } catch (Exception e) {
            log.error("Falló la limpieza de reservas vencidas", e);
        }
    }

    /** Devuelve cuántas reservas liberó. */
    @Transactional
    public int liberarReservasVencidas() {
        LocalDateTime limite = LocalDateTime.now(reloj).minusMinutes(minutosExpiracion);
        List<Boleto> vencidos = boletoRepository.buscarReservasVencidasConBloqueo(limite);

        // Un solo correo por persona y sorteo, con todos sus números vencidos
        Map<String, List<Boleto>> porPersonaYSorteo = new LinkedHashMap<>();
        for (Boleto b : vencidos) {
            if (b.getUsuario() != null) {
                porPersonaYSorteo.computeIfAbsent(b.getUsuario().getId() + ":" + b.getSorteo().getId(), k -> new java.util.ArrayList<>()).add(b);
            }
        }
        porPersonaYSorteo.values().forEach(this::avisarVencimiento);

        vencidos.forEach(Boleto::liberar);
        if (!vencidos.isEmpty()) {
            boletoRepository.saveAll(vencidos);
            log.info("Se liberaron {} reservas vencidas", vencidos.size());
        }
        return vencidos.size();
    }

    private void avisarVencimiento(List<Boleto> boletos) {
        Boleto primero = boletos.get(0);
        String numeros = boletos.stream().map(b -> String.valueOf(b.getNumero())).collect(java.util.stream.Collectors.joining(", "));
        String cuerpo = "Hola " + primero.getUsuario().getNombre() + ",\n\n" +
                "Tu reserva (números " + numeros + ") en el sorteo \"" + primero.getSorteo().getTitulo() +
                "\" venció porque no reportaste el pago a tiempo. Los números volvieron a estar disponibles.\n\n" +
                "Si aún quieres participar, vuelve a elegirlos en la página del sorteo.";
        emailService.enviar(primero.getUsuario().getCorreo(), "Tu reserva venció - " + primero.getSorteo().getTitulo(), cuerpo);
    }
}
