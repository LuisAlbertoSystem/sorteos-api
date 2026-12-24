package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class BoletoIdsDTO {

    @NotEmpty(message = "Indica al menos un número")
    @Size(max = 500, message = "No puedes procesar más de 500 números a la vez")
    private List<Long> boletoIds;
}
