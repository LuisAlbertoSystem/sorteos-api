package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.CambiarPasswordDTO;
import com.lecherazo.sorteosapi.dto.CuentaUpdateDTO;
import com.lecherazo.sorteosapi.dto.UsuarioDTO;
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

    @GetMapping
    public UsuarioDTO obtener(Authentication auth) {
        return usuarioService.miCuenta(auth.getName());
    }

    @PutMapping
    public UsuarioDTO actualizar(@Valid @RequestBody CuentaUpdateDTO dto, Authentication auth) {
        return usuarioService.actualizarMiCuenta(auth.getName(), dto);
    }

    @PutMapping("/password")
    public String cambiarPassword(@Valid @RequestBody CambiarPasswordDTO dto, Authentication auth) {
        usuarioService.cambiarPassword(auth.getName(), dto.getPasswordActual(), dto.getPasswordNueva());
        return "Contraseña actualizada correctamente";
    }
}
