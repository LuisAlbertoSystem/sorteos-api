package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CambiarPasswordDTO {

    @NotBlank(message = "Ingresa tu contraseña actual")
    private String passwordActual;

    @NotBlank(message = "Ingresa la nueva contraseña")
    @Size(min = 6, max = 72, message = "La nueva contraseña debe tener entre 6 y 72 caracteres")
    private String passwordNueva;
}
