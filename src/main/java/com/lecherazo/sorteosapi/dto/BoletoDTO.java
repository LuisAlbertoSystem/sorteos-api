package com.lecherazo.sorteosapi.dto;

import com.lecherazo.sorteosapi.model.Boleto;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class BoletoDTO {
    private Long id;
    private Integer numero;
    private String estado;
    private LocalDateTime fechaCompra;
    private String codigoPago;
    private Long sorteoId;
    private String sorteoTitulo;
    private BigDecimal precioPorNumero;
    private Long usuarioId;
    private String usuarioNombre;
    private String usuarioCorreo;
    private String usuarioTelefono;

    public static BoletoDTO fromEntity(Boleto b) {
        BoletoDTO dto = new BoletoDTO();
        dto.setId(b.getId());
        dto.setNumero(b.getNumero());
        dto.setEstado(b.getEstado() != null ? b.getEstado().name() : null);
        dto.setFechaCompra(b.getFechaCompra());
        dto.setCodigoPago(b.getCodigoPago());
        if (b.getSorteo() != null) {
            dto.setSorteoId(b.getSorteo().getId());
            dto.setSorteoTitulo(b.getSorteo().getTitulo());
            dto.setPrecioPorNumero(b.getSorteo().getPrecioPorNumero());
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
