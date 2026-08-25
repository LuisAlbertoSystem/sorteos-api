package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.ConfirmarRecuperacionDTO;
import com.lecherazo.sorteosapi.dto.LoginRequestDTO;
import com.lecherazo.sorteosapi.dto.LoginResponseDTO;
import com.lecherazo.sorteosapi.dto.SolicitarRecuperacionDTO;
import com.lecherazo.sorteosapi.security.JwtUtil;
import com.lecherazo.sorteosapi.security.UsuarioDetails;
import com.lecherazo.sorteosapi.service.UsuarioService;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final UsuarioService usuarioService;

    public AuthController(AuthenticationManager authenticationManager, JwtUtil jwtUtil, UsuarioService usuarioService) {
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.usuarioService = usuarioService;
    }

    @PostMapping("/login")
    public LoginResponseDTO login(@Valid @RequestBody LoginRequestDTO dto) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(dto.getCorreo(), dto.getPassword())
        );
        UsuarioDetails usuarioDetails = (UsuarioDetails) authentication.getPrincipal();
        String rol = usuarioDetails.getUsuario().getRol().name();
        String token = jwtUtil.generarToken(dto.getCorreo(), rol);
        return new LoginResponseDTO(token, dto.getCorreo(), rol);
    }

    @PostMapping("/solicitar-recuperacion")
    public String solicitarRecuperacion(@Valid @RequestBody SolicitarRecuperacionDTO dto) {
        usuarioService.solicitarRecuperacion(dto.getCorreo());
        return "Si el correo existe, te enviamos un código de recuperación";
    }

    @PostMapping("/confirmar-recuperacion")
    public String confirmarRecuperacion(@Valid @RequestBody ConfirmarRecuperacionDTO dto) {
        usuarioService.confirmarRecuperacion(dto);
        return "Contraseña actualizada correctamente";
    }
}