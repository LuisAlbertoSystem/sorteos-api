package com.lecherazo.sorteosapi.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** Vista pública de un número: sin datos del comprador. */
@Data
@AllArgsConstructor
public class TableroDTO {
    private Integer numero;
    private String estado; // DISPONIBLE, RESERVADO, VENDIDO
}
