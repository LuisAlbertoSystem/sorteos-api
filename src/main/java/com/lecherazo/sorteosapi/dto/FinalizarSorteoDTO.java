package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class FinalizarSorteoDTO {

    @NotNull(message = "El número ganador es obligatorio")
    private Integer numeroGanador;
}
