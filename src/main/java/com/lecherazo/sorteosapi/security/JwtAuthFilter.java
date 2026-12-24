package com.lecherazo.sorteosapi.security;

import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Autentica con el JWT. Si el token es inválido, está vencido, el usuario ya no existe o la versión
 * ({@code v}) no coincide con la actual del usuario (cambió su contraseña), la petición sigue sin
 * autenticar: las rutas protegidas responderán 401 en JSON.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UsuarioRepository usuarioRepository;

    public JwtAuthFilter(JwtUtil jwtUtil, UsuarioRepository usuarioRepository) {
        this.jwtUtil = jwtUtil;
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            autenticar(authHeader.substring(7), request);
        }
        filterChain.doFilter(request, response);
    }

    private void autenticar(String token, HttpServletRequest request) {
        Optional<Claims> claims = jwtUtil.leer(token);
        if (claims.isEmpty() || claims.get().getSubject() == null) {
            return;
        }
        Optional<Usuario> usuario = usuarioRepository.findByCorreoIgnoreCase(claims.get().getSubject());
        if (usuario.isEmpty() || usuario.get().getTokenVersion() != JwtUtil.version(claims.get())) {
            return;
        }
        var detalles = new UsuarioDetails(usuario.get());
        var authToken = new UsernamePasswordAuthenticationToken(detalles, null, detalles.getAuthorities());
        authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authToken);
    }
}
