package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.DevolucionDTO;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Devolucion;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.DevolucionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class FinanzasService {

    private final DevolucionRepository devolucionRepository;
    private final BoletoRepository boletoRepository;
    private final AuditoriaService auditoriaService;

    public FinanzasService(DevolucionRepository devolucionRepository, BoletoRepository boletoRepository,
                           AuditoriaService auditoriaService) {
        this.devolucionRepository = devolucionRepository;
        this.boletoRepository = boletoRepository;
        this.auditoriaService = auditoriaService;
    }

    public List<DevolucionDTO> devoluciones() {
        return devolucionRepository.findAllByOrderByCreadaDesc().stream().map(DevolucionDTO::fromEntity).toList();
    }

    @Transactional
    public DevolucionDTO marcarRealizada(Long id, String correoAdmin) {
        Devolucion d = devolucionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Devolución no encontrada"));
        if (d.getEstado() == Devolucion.Estado.REALIZADA) {
            throw new RuntimeException("Esta devolución ya fue realizada");
        }
        d.setEstado(Devolucion.Estado.REALIZADA);
        d.setRealizada(LocalDateTime.now());
        auditoriaService.registrar(correoAdmin, "DEVOLUCION_REALIZADA",
                "devolución " + id + ": número " + d.getNumero() + " de " + d.getUsuario().getCorreo() + " por S/ " + d.getMonto());
        return DevolucionDTO.fromEntity(devolucionRepository.save(d));
    }

    /** CSV con separador ';' y BOM UTF-8 para que Excel lo abra bien en español. */
    @Transactional(readOnly = true)
    public String reporteVentasCsv() {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Sorteo;Número;Estado;Cliente;Correo;Teléfono;Código de operación;Precio;Fecha reserva\n");
        for (Boleto b : boletoRepository.findAll()) {
            if (b.getEstado() == Boleto.Estado.DISPONIBLE) continue;
            sb.append(celda(b.getSorteo().getTitulo())).append(';')
              .append(b.getNumero()).append(';')
              .append(b.getEstado()).append(';')
              .append(celda(b.getUsuario() != null ? b.getUsuario().getNombre() : "")).append(';')
              .append(celda(b.getUsuario() != null ? b.getUsuario().getCorreo() : "")).append(';')
              .append(celda(b.getUsuario() != null ? b.getUsuario().getTelefono() : "")).append(';')
              .append(celda(b.getCodigoPago())).append(';')
              .append(b.getSorteo().getPrecioPorNumero()).append(';')
              .append(b.getFechaCompra() != null ? b.getFechaCompra().format(f) : "")
              .append('\n');
        }
        return sb.toString();
    }

    private String celda(String valor) {
        if (valor == null) return "";
        String v = valor.replace("\"", "\"\"");
        return v.contains(";") || v.contains("\"") || v.contains("\n") ? "\"" + v + "\"" : v;
    }
}
