package com.lecherazo.sorteosapi.dto;

import com.lecherazo.sorteosapi.model.Devolucion;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class DevolucionDTO {
    private Long id;
    private String sorteoTitulo;
    private Integer numero;
    private BigDecimal monto;
    private String codigoPago;
    private String estado;
    private String usuarioNombre;
    private String usuarioCorreo;
    private String usuarioTelefono;
    private LocalDateTime creada;
    private LocalDateTime realizada;

    public static DevolucionDTO fromEntity(Devolucion d) {
        DevolucionDTO dto = new DevolucionDTO();
        dto.setId(d.getId());
        dto.setSorteoTitulo(d.getSorteo().getTitulo());
        dto.setNumero(d.getNumero());
        dto.setMonto(d.getMonto());
        dto.setCodigoPago(d.getCodigoPago());
        dto.setEstado(d.getEstado().name());
        dto.setUsuarioNombre(d.getUsuario().getNombre());
        dto.setUsuarioCorreo(d.getUsuario().getCorreo());
        dto.setUsuarioTelefono(d.getUsuario().getTelefono());
        dto.setCreada(d.getCreada());
        dto.setRealizada(d.getRealizada());
        return dto;
    }
}
