package com.lecherazo.sorteosapi.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;

@Component
public class JwtUtil {

    static final int MIN_BYTES_SECRETO = 32;

    @Value("${jwt.secret:}")
    private String secret;

    @Value("${jwt.expiration}")
    private long expiration;

    private SecretKey clave;

    /** Falla al arrancar, con un mensaje claro, si el secreto es demasiado corto. */
    @PostConstruct
    void validarSecreto() {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_BYTES_SECRETO) {
            throw new IllegalStateException("JWT_SECRET (jwt.secret) debe tener al menos " + MIN_BYTES_SECRETO
                    + " bytes (se recomiendan 64 caracteres aleatorios). Defínelo en el archivo .env o como variable de entorno.");
        }
        this.clave = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** Genera un token para el correo y rol dados. {@code v} es la versión de token del usuario. */
    public String generarToken(String correo, String rol, int version) {
        return Jwts.builder()
                .subject(correo)
                .claim("rol", rol)
                .claim("v", version)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(clave)
                .compact();
    }

    /** Devuelve los datos del token si la firma es correcta y no venció; vacío en cualquier otro caso. */
    public Optional<Claims> leer(String token) {
        try {
            return Optional.of(Jwts.parser().verifyWith(clave).build().parseSignedClaims(token).getPayload());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public static int version(Claims claims) {
        Object v = claims.get("v");
        return v instanceof Number n ? n.intValue() : -1;
    }
}
