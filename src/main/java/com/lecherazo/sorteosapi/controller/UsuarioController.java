package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.UsuarioActualizarDTO;
import com.lecherazo.sorteosapi.dto.UsuarioCreateDTO;
import com.lecherazo.sorteosapi.dto.UsuarioDTO;
import com.lecherazo.sorteosapi.security.ClienteIp;
import com.lecherazo.sorteosapi.security.LimitadorPeticiones;
import com.lecherazo.sorteosapi.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService usuarioService;
    private final LimitadorPeticiones limitador;

    public UsuarioController(UsuarioService usuarioService, LimitadorPeticiones limitador) {
        this.usuarioService = usuarioService;
        this.limitador = limitador;
    }

    @GetMapping
    public List<UsuarioDTO> listar() {
        return usuarioService.listarTodos();
    }

    @GetMapping("/{id}")
    public UsuarioDTO buscarPorId(@PathVariable Long id) {
        return usuarioService.buscarPorId(id);
    }

    /** Registro público. */
    @PostMapping
    public ResponseEntity<UsuarioDTO> crear(@Valid @RequestBody UsuarioCreateDTO dto, HttpServletRequest request) {
        limitador.verificar("registro", ClienteIp.de(request), 10, Duration.ofHours(1));
        return ResponseEntity.status(201).body(usuarioService.crear(dto));
    }

    @PutMapping("/{id}")
    public UsuarioDTO actualizar(@PathVariable Long id, @Valid @RequestBody UsuarioActualizarDTO dto, Authentication auth) {
        return usuarioService.actualizar(id, dto, auth.getName());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id, Authentication auth) {
        usuarioService.eliminar(id, auth.getName());
        return ResponseEntity.noContent().build();
    }
}
