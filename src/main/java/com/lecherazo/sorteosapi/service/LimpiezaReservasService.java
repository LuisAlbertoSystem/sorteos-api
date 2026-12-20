package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class LimpiezaReservasService {

    private static final Logger log = LoggerFactory.getLogger(LimpiezaReservasService.class);

    private final BoletoRepository boletoRepository;
    private final EmailService emailService;

    @Value("${app.reserva.minutos-expiracion}")
    private int minutosExpiracion;

    public LimpiezaReservasService(BoletoRepository boletoRepository, EmailService emailService) {
        this.boletoRepository = boletoRepository;
        this.emailService = emailService;
    }

    @Scheduled(fixedRate = 5 * 60 * 1000) // corre cada 5 minutos
    @Transactional
    public void liberarReservasVencidas() {
        LocalDateTime limite = LocalDateTime.now().minusMinutes(minutosExpiracion);
        List<Boleto> vencidos = boletoRepository.buscarReservasVencidas(limite);

        for (Boleto b : vencidos) {
            if (b.getUsuario() != null) {
                avisarVencimiento(b);
            }
            b.setEstado(Boleto.Estado.DISPONIBLE);
            b.setUsuario(null);
            b.setFechaCompra(null);
        }

        if (!vencidos.isEmpty()) {
            boletoRepository.saveAll(vencidos);
        }
    }

    private void avisarVencimiento(Boleto b) {
        try {
            String cuerpo = "Hola " + b.getUsuario().getNombre() + ",\n\n" +
                    "Tu reserva del número " + b.getNumero() + " en el sorteo \"" + b.getSorteo().getTitulo() +
                    "\" venció porque no reportamos el pago a tiempo. El número volvió a estar disponible.\n\n" +
                    "Si aún quieres participar, vuelve a elegirlo en la página del sorteo.";
            emailService.enviar(b.getUsuario().getCorreo(), "Tu reserva venció - " + b.getSorteo().getTitulo(), cuerpo);
        } catch (Exception e) {
            log.warn("No se pudo avisar el vencimiento del boleto {}: {}", b.getId(), e.getMessage());
        }
    }
}
