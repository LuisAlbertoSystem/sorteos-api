package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Registro público de una cuenta. */
@Data
public class UsuarioCreateDTO {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 120, message = "El nombre no puede pasar de 120 caracteres")
    private String nombre;

    @NotBlank(message = "El correo es obligatorio")
    @Email(message = "El correo no tiene un formato válido")
    @Size(max = 200, message = "El correo no puede pasar de 200 caracteres")
    private String correo;

    @Size(max = 30, message = "El teléfono no puede pasar de 30 caracteres")
    private String telefono; // opcional

    @NotBlank(message = "La contraseña es obligatoria")
    @Size(min = 6, max = 72, message = "La contraseña debe tener entre 6 y 72 caracteres")
    private String password;

    /** Debe ser true: acepta las bases y confirma que es mayor de 18 años. */
    private Boolean aceptaTerminos;

    /** Los espacios alrededor del correo no cuentan (antes de validar el formato). */
    public void setCorreo(String correo) {
        this.correo = correo == null ? null : correo.trim();
    }
}
