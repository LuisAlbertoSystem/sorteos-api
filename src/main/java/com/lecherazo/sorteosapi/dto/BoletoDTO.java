package com.lecherazo.sorteosapi.dto;

import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class BoletoDTO {
    private Long id;
    private Integer numero;
    private String estado;
    private LocalDateTime fechaCompra;
    private LocalDateTime expiraEn;
    private String codigoPago;
    private LocalDateTime fechaReporte;
    private boolean tieneComprobante;
    private Long sorteoId;
    private String sorteoTitulo;
    private String sorteoEstado;
    private BigDecimal precioPorNumero;
    private boolean ganador;
    /** Posición sorteada de este número (1 = primer premio), si salió en el sorteo. */
    private Integer posicion;
    /** Salió como suplente: recibe un premio solo si otro no se entrega. */
    private boolean suplente;
    private Long usuarioId;
    private String usuarioNombre;
    private String usuarioCorreo;
    private String usuarioTelefono;

    public static BoletoDTO fromEntity(Boleto b, int minutosReserva) {
        BoletoDTO dto = new BoletoDTO();
        dto.setId(b.getId());
        dto.setNumero(b.getNumero());
        dto.setEstado(b.getEstado() != null ? b.getEstado().name() : null);
        dto.setFechaCompra(b.getFechaCompra());
        // La reserva solo vence mientras no se reporte el pago
        boolean vence = b.getEstado() == Boleto.Estado.RESERVADO && b.getFechaCompra() != null
                && (b.getCodigoPago() == null || b.getCodigoPago().isBlank());
        dto.setExpiraEn(vence ? b.getFechaCompra().plusMinutes(minutosReserva) : null);
        dto.setCodigoPago(b.getCodigoPago());
        dto.setFechaReporte(b.getFechaReporte());
        dto.setTieneComprobante(b.getComprobante() != null && !b.getComprobante().isBlank());
        Sorteo s = b.getSorteo();
        if (s != null) {
            dto.setSorteoId(s.getId());
            dto.setSorteoTitulo(s.getTitulo());
            dto.setSorteoEstado(s.getEstado() != null ? s.getEstado().name() : null);
            dto.setPrecioPorNumero(s.getPrecioPorNumero());
            dto.setGanador(s.getEstado() == Sorteo.Estado.FINALIZADO && s.getNumeroGanador() != null
                    && s.getNumeroGanador().equals(b.getNumero()));
            if (dto.isGanador()) {
                dto.setPosicion(1);
            }
        }
        if (b.getUsuario() != null) {
            dto.setUsuarioId(b.getUsuario().getId());
            dto.setUsuarioNombre(b.getUsuario().getNombre());
            dto.setUsuarioCorreo(b.getUsuario().getCorreo());
            dto.setUsuarioTelefono(b.getUsuario().getTelefono());
        }
        return dto;
    }
}
