package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Devolucion;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.DevolucionRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cancela un sorteo activo o cerrado. Los números reservados (sin pagar) se liberan.
 * Los números ya vendidos generan una devolución pendiente por cada uno.
 */
@Service
public class CancelacionService {

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final DevolucionRepository devolucionRepository;
    private final EmailService emailService;
    private final AuditoriaService auditoriaService;
    private final Clock reloj;
    private final ConteosSorteo conteos;

    public CancelacionService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                              DevolucionRepository devolucionRepository, EmailService emailService,
                              AuditoriaService auditoriaService, Clock reloj, ConteosSorteo conteos) {
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.devolucionRepository = devolucionRepository;
        this.emailService = emailService;
        this.auditoriaService = auditoriaService;
        this.reloj = reloj;
        this.conteos = conteos;
    }

    @Transactional
    public SorteoDTO cancelar(Long sorteoId, String correoAdmin) {
        Sorteo sorteo = sorteoRepository.buscarConBloqueoExclusivo(sorteoId)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + sorteoId));
        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO && sorteo.getEstado() != Sorteo.Estado.CERRADO) {
            throw new Conflicto("Solo se pueden cancelar sorteos activos o cerrados");
        }

        LocalDateTime ahora = LocalDateTime.now(reloj);
        // Por correo: números que se liberaron y números que hay que devolver
        Map<String, Avisos> avisos = new LinkedHashMap<>();
        int devoluciones = 0;

        for (Boleto b : boletoRepository.listarConUsuarioPorEstado(sorteoId, Boleto.Estado.RESERVADO)) {
            avisos.computeIfAbsent(b.getUsuario().getCorreo(), k -> new Avisos(b.getUsuario())).liberados.add(b.getNumero());
        }
        for (Boleto b : boletoRepository.listarConUsuarioPorEstado(sorteoId, Boleto.Estado.VENDIDO)) {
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
        boletoRepository.liberarReservasDelSorteo(sorteoId);

        sorteo.setEstado(Sorteo.Estado.CANCELADO);
        Sorteo guardado = sorteoRepository.save(sorteo);

        auditoriaService.registrar(correoAdmin, "SORTEO_CANCELADO",
                "sorteo " + sorteoId + " (" + sorteo.getTitulo() + "), devoluciones pendientes: " + devoluciones);

        avisos.values().forEach(a -> notificar(a, sorteo.getTitulo()));
        return SorteoDTO.fromEntity(guardado, conteos.de(sorteoId));
    }

    private void notificar(Avisos a, String titulo) {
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
    }

    private static class Avisos {
        final Usuario usuario;
        final List<Integer> liberados = new ArrayList<>();
        final List<Integer> devueltos = new ArrayList<>();

        Avisos(Usuario usuario) {
            this.usuario = usuario;
        }
    }
}
