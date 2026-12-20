package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Devolucion;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.DevolucionRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Cancela un sorteo activo. Los números reservados (sin pagar) se liberan.
 * Los números ya vendidos generan una devolución pendiente por cada uno.
 */
@Service
public class CancelacionService {

    private static final Logger log = LoggerFactory.getLogger(CancelacionService.class);

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final DevolucionRepository devolucionRepository;
    private final EmailService emailService;
    private final AuditoriaService auditoriaService;

    public CancelacionService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                              DevolucionRepository devolucionRepository, EmailService emailService,
                              AuditoriaService auditoriaService) {
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.devolucionRepository = devolucionRepository;
        this.emailService = emailService;
        this.auditoriaService = auditoriaService;
    }

    @Transactional
    public SorteoDTO cancelar(Long sorteoId, String correoAdmin) {
        Sorteo sorteo = sorteoRepository.findById(sorteoId)
                .orElseThrow(() -> new RuntimeException("Sorteo no encontrado con id " + sorteoId));
        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO) {
            throw new RuntimeException("Solo se pueden cancelar sorteos activos");
        }

        LocalDateTime ahora = LocalDateTime.now();
        // Por correo: números que se liberaron y números que hay que devolver
        Map<String, Avisos> avisos = new LinkedHashMap<>();
        int devoluciones = 0;

        List<Boleto> boletos = boletoRepository.findBySorteoId(sorteoId);
        for (Boleto b : boletos) {
            if (b.getEstado() == Boleto.Estado.RESERVADO) {
                avisos.computeIfAbsent(b.getUsuario().getCorreo(), k -> new Avisos(b.getUsuario())).liberados.add(b.getNumero());
                b.setEstado(Boleto.Estado.DISPONIBLE);
                b.setUsuario(null);
                b.setFechaCompra(null);
                b.setCodigoPago(null);
            } else if (b.getEstado() == Boleto.Estado.VENDIDO) {
                Usuario u = b.getUsuario();
                Devolucion d = new Devolucion();
                d.setSorteo(sorteo);
                d.setUsuario(u);
                d.setNumero(b.getNumero());
                d.setMonto(sorteo.getPrecioPorNumero());
                d.setCodigoPago(b.getCodigoPago());
                d.setEstado(Devolucion.Estado.PENDIENTE);
                d.setCreada(ahora);
                devolucionRepository.save(d);
                devoluciones++;
                avisos.computeIfAbsent(u.getCorreo(), k -> new Avisos(u)).devueltos.add(b.getNumero());
            }
        }
        boletoRepository.saveAll(boletos);

        sorteo.setEstado(Sorteo.Estado.CANCELADO);
        SorteoDTO dto = SorteoDTO.fromEntity(sorteoRepository.save(sorteo));

        auditoriaService.registrar(correoAdmin, "SORTEO_CANCELADO",
                "sorteo " + sorteoId + " (" + sorteo.getTitulo() + "), devoluciones pendientes: " + devoluciones);

        avisos.values().forEach(a -> notificar(a, sorteo.getTitulo()));
        return dto;
    }

    private void notificar(Avisos a, String titulo) {
        try {
            StringBuilder cuerpo = new StringBuilder("Hola " + a.usuario.getNombre() + ",\n\n");
            cuerpo.append("Lamentamos informarte que el sorteo \"").append(titulo).append("\" fue cancelado.\n\n");
            if (!a.liberados.isEmpty()) {
                cuerpo.append("Tus números reservados sin pagar fueron liberados: ").append(a.liberados).append(".\n\n");
            }
            if (!a.devueltos.isEmpty()) {
                cuerpo.append("Tus números pagados ").append(a.devueltos)
                        .append(" serán devueltos. Nos comunicaremos contigo para coordinar la devolución.\n\n");
            }
            cuerpo.append("Gracias por tu participación.");
            emailService.enviar(a.usuario.getCorreo(), "Sorteo cancelado: " + titulo, cuerpo.toString());
        } catch (Exception e) {
            log.warn("No se pudo enviar el aviso de cancelación a {}: {}", a.usuario.getCorreo(), e.getMessage());
        }
    }

    private static class Avisos {
        final Usuario usuario;
        final List<Integer> liberados = new java.util.ArrayList<>();
        final List<Integer> devueltos = new java.util.ArrayList<>();

        Avisos(Usuario usuario) {
            this.usuario = usuario;
        }
    }
}
