package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.CambiarPasswordDTO;
import com.lecherazo.sorteosapi.service.UsuarioService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Operaciones del propio usuario autenticado (cualquier rol). */
@RestController
@RequestMapping("/api/cuenta")
public class CuentaController {

    private final UsuarioService usuarioService;

    public CuentaController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @PutMapping("/password")
    public String cambiarPassword(@Valid @RequestBody CambiarPasswordDTO dto, Authentication auth) {
        usuarioService.cambiarPassword(auth.getName(), dto.getPasswordActual(), dto.getPasswordNueva());
        return "Contraseña actualizada correctamente";
    }
}
