package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.ConfirmarRecuperacionDTO;
import com.lecherazo.sorteosapi.dto.LoginRequestDTO;
import com.lecherazo.sorteosapi.dto.LoginResponseDTO;
import com.lecherazo.sorteosapi.dto.SolicitarRecuperacionDTO;
import com.lecherazo.sorteosapi.exception.DemasiadasPeticiones;
import com.lecherazo.sorteosapi.exception.NoAutenticado;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.security.ClienteIp;
import com.lecherazo.sorteosapi.security.JwtUtil;
import com.lecherazo.sorteosapi.security.LimitadorPeticiones;
import com.lecherazo.sorteosapi.security.LoginLimiter;
import com.lecherazo.sorteosapi.security.UsuarioDetails;
import com.lecherazo.sorteosapi.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final UsuarioService usuarioService;
    private final LoginLimiter loginLimiter;
    private final LimitadorPeticiones limitador;

    public AuthController(AuthenticationManager authenticationManager, JwtUtil jwtUtil,
                          UsuarioService usuarioService, LoginLimiter loginLimiter, LimitadorPeticiones limitador) {
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.usuarioService = usuarioService;
        this.loginLimiter = loginLimiter;
        this.limitador = limitador;
    }

    @PostMapping("/login")
    public LoginResponseDTO login(@Valid @RequestBody LoginRequestDTO dto, HttpServletRequest request) {
        limitador.verificar("login", ClienteIp.de(request), 30, Duration.ofMinutes(15));
        String correo = UsuarioService.normalizarCorreo(dto.getCorreo());
        long espera = loginLimiter.segundosRestantes(correo);
        if (espera > 0) {
            throw new DemasiadasPeticiones("Demasiados intentos fallidos. Espera 15 minutos e inténtalo de nuevo.", espera);
        }
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(correo, dto.getPassword()));
            Usuario usuario = ((UsuarioDetails) authentication.getPrincipal()).getUsuario();
            loginLimiter.registrarExito(correo);
            String token = jwtUtil.generarToken(usuario.getCorreo(), usuario.getRol().name(), usuario.getTokenVersion());
            return new LoginResponseDTO(token, usuario.getCorreo(), usuario.getRol().name(), usuario.getNombre());
        } catch (AuthenticationException e) {
            loginLimiter.registrarFallo(correo);
            throw new NoAutenticado("Correo o contraseña incorrectos");
        }
    }

    @PostMapping("/solicitar-recuperacion")
    public String solicitarRecuperacion(@Valid @RequestBody SolicitarRecuperacionDTO dto, HttpServletRequest request) {
        String correo = UsuarioService.normalizarCorreo(dto.getCorreo());
        limitador.verificar("recuperacion-ip", ClienteIp.de(request), 20, Duration.ofHours(1));
        limitador.verificar("recuperacion-correo", correo, 3, Duration.ofHours(1));
        usuarioService.solicitarRecuperacion(correo);
        return "Si el correo existe, te enviamos un código de recuperación";
    }

    @PostMapping("/confirmar-recuperacion")
    public String confirmarRecuperacion(@Valid @RequestBody ConfirmarRecuperacionDTO dto, HttpServletRequest request) {
        limitador.verificar("confirmar-recuperacion", ClienteIp.de(request), 20, Duration.ofHours(1));
        usuarioService.confirmarRecuperacion(dto);
        return "Contraseña actualizada correctamente";
    }
}
