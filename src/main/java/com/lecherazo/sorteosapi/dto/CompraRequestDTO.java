package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** Cuerpo opcional de la compra: cuántos al azar, o exactamente cuáles. */
@Data
public class CompraRequestDTO {

    @Min(value = 1, message = "La cantidad debe ser al menos 1")
    @Max(value = 100, message = "La cantidad no puede pasar de 100")
    private Integer cantidad;

    @Size(max = 100, message = "No puedes pedir más de 100 números a la vez")
    private List<Integer> numeros;
}
