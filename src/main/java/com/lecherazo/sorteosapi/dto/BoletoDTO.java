package com.lecherazo.sorteosapi.dto;

import com.lecherazo.sorteosapi.model.Boleto;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class BoletoDTO {
    private Long id;
    private Integer numero;
    private String estado;
    private LocalDateTime fechaCompra;
    private String codigoPago;
    private Long sorteoId;
    private Long usuarioId;
    private String usuarioNombre;

    public static BoletoDTO fromEntity(Boleto b) {
        BoletoDTO dto = new BoletoDTO();
        dto.setId(b.getId());
        dto.setNumero(b.getNumero());
        dto.setEstado(b.getEstado() != null ? b.getEstado().name() : null);
        dto.setFechaCompra(b.getFechaCompra());
        dto.setCodigoPago(b.getCodigoPago());
        dto.setSorteoId(b.getSorteo() != null ? b.getSorteo().getId() : null);
        dto.setUsuarioId(b.getUsuario() != null ? b.getUsuario().getId() : null);
        dto.setUsuarioNombre(b.getUsuario() != null ? b.getUsuario().getNombre() : null);
        return dto;
    }
}