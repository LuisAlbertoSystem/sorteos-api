package com.lecherazo.sorteosapi.dto;

import com.lecherazo.sorteosapi.model.Usuario;
import lombok.Data;

@Data
public class UsuarioDTO {
    private Long id;
    private String nombre;
    private String correo;
    private String telefono;
    private String rol;

    public static UsuarioDTO fromEntity(Usuario u) {
        UsuarioDTO dto = new UsuarioDTO();
        dto.setId(u.getId());
        dto.setNombre(u.getNombre());
        dto.setCorreo(u.getCorreo());
        dto.setTelefono(u.getTelefono());
        dto.setRol(u.getRol() != null ? u.getRol().name() : null);
        return dto;
        // fíjate: password NUNCA se copia aquí
    }
}
