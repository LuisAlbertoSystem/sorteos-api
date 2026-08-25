package com.lecherazo.sorteosapi.dto;

import com.lecherazo.sorteosapi.model.Sorteo;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SorteoDTO {
    private Long id;
    private String titulo;
    private String descripcion;
    private Integer totalNumeros;
    private BigDecimal precioPorNumero;
    private LocalDateTime fechaSorteo;
    private String estado;
    private String imagenUrl;
    private String ganadorNombre;

    public static SorteoDTO fromEntity(Sorteo s) {
        SorteoDTO dto = new SorteoDTO();
        dto.setId(s.getId());
        dto.setTitulo(s.getTitulo());
        dto.setDescripcion(s.getDescripcion());
        dto.setTotalNumeros(s.getTotalNumeros());
        dto.setPrecioPorNumero(s.getPrecioPorNumero());
        dto.setFechaSorteo(s.getFechaSorteo());
        dto.setEstado(s.getEstado() != null ? s.getEstado().name() : null);
        dto.setImagenUrl(s.getImagenUrl());
        dto.setGanadorNombre(s.getGanador() != null ? s.getGanador().getNombre() : null);
        return dto;
    }
}