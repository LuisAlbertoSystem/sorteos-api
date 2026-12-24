package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class BoletoCreateDTO {

    @NotNull(message = "El número es obligatorio")
    @Min(value = 0, message = "El número no puede ser negativo")
    private Integer numero;

    @NotNull(message = "El sorteo es obligatorio")
    private Long sorteoId;
}
