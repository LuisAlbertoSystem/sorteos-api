package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SorteoCreateDTO {

    @NotBlank(message = "El título es obligatorio")
    private String titulo;

    private String descripcion;

    @NotNull(message = "El total de números es obligatorio")
    @Positive(message = "El total de números debe ser mayor a 0")
    private Integer totalNumeros;

    @NotNull(message = "El precio por número es obligatorio")
    @Positive(message = "El precio debe ser mayor a 0")
    private BigDecimal precioPorNumero;

    private LocalDateTime fechaSorteo;
}