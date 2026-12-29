package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Datos que la persona puede cambiar de su propia cuenta. */
@Data
public class CuentaUpdateDTO {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 120, message = "El nombre no puede pasar de 120 caracteres")
    private String nombre;

    @Size(max = 30, message = "El teléfono no puede pasar de 30 caracteres")
    private String telefono;
}
