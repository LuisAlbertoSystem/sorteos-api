package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class BoletoCreateDTO {

    @NotNull(message = "El número es obligatorio")
    @Positive(message = "El número debe ser mayor a 0")
    private Integer numero;

    @NotNull(message = "El sorteo es obligatorio")
    private Long sorteoId;
}