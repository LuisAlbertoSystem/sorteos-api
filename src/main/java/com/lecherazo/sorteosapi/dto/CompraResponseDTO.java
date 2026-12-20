package com.lecherazo.sorteosapi.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class CompraResponseDTO {
    private Long boletoId;
    private Integer numero;
    private String sorteoTitulo;
    private BigDecimal monto;
    private String mensaje;
}
