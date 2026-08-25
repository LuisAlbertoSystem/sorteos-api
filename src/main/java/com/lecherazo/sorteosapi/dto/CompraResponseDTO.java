package com.lecherazo.sorteosapi.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class CompraResponseDTO {
    private Long boletoId;
    private Integer numero;
    private String sorteoTitulo;
    private String mensaje;
}