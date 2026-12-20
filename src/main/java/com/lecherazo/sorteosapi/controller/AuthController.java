package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.ConfirmarRecuperacionDTO;
import com.lecherazo.sorteosapi.dto.LoginRequestDTO;
import com.lecherazo.sorteosapi.dto.LoginResponseDTO;
import com.lecherazo.sorteosapi.dto.SolicitarRecuperacionDTO;
import com.lecherazo.sorteosapi.exception.ErrorResponseDTO;
import com.lecherazo.sorteosapi.security.JwtUtil;
import com.lecherazo.sorteosapi.security.LoginLimiter;
import com.lecherazo.sorteosapi.security.UsuarioDetails;
import com.lecherazo.sorteosapi.service.UsuarioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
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
    private final LoginLimiter loginLimiter;

    public AuthController(AuthenticationManager authenticationManager, JwtUtil jwtUtil,
                          UsuarioService usuarioService, LoginLimiter loginLimiter) {
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.usuarioService = usuarioService;
        this.loginLimiter = loginLimiter;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequestDTO dto) {
        if (loginLimiter.bloqueado(dto.getCorreo())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(new ErrorResponseDTO("Demasiados intentos fallidos. Espera 15 minutos e inténtalo de nuevo."));
        }
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(dto.getCorreo(), dto.getPassword()));
            UsuarioDetails detalles = (UsuarioDetails) authentication.getPrincipal();
            String rol = detalles.getUsuario().getRol().name();
            loginLimiter.registrarExito(dto.getCorreo());
            String token = jwtUtil.generarToken(dto.getCorreo(), rol);
            return ResponseEntity.ok(new LoginResponseDTO(token, dto.getCorreo(), rol));
        } catch (BadCredentialsException e) {
            loginLimiter.registrarFallo(dto.getCorreo());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ErrorResponseDTO("Correo o contraseña incorrectos"));
        }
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
