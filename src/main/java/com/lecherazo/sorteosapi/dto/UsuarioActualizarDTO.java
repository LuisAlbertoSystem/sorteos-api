package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Edición de un usuario por el administrador (no toca la contraseña). */
@Data
public class UsuarioActualizarDTO {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 120, message = "El nombre no puede pasar de 120 caracteres")
    private String nombre;

    @NotBlank(message = "El correo es obligatorio")
    @Email(message = "El correo no tiene un formato válido")
    @Size(max = 200, message = "El correo no puede pasar de 200 caracteres")
    private String correo;

    @Size(max = 30, message = "El teléfono no puede pasar de 30 caracteres")
    private String telefono;

    /** Los espacios alrededor del correo no cuentan (antes de validar el formato). */
    public void setCorreo(String correo) {
        this.correo = correo == null ? null : correo.trim();
    }
}
