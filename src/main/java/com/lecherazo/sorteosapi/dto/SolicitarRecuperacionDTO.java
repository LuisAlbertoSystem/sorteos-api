package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SolicitarRecuperacionDTO {

    @NotBlank(message = "El correo es obligatorio")
    @Email(message = "El correo no tiene un formato válido")
    private String correo;

    /** Los espacios alrededor del correo no cuentan (antes de validar el formato). */
    public void setCorreo(String correo) {
        this.correo = correo == null ? null : correo.trim();
    }
}
