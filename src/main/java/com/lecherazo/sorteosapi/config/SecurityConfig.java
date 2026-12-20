package com.lecherazo.sorteosapi.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.lecherazo.sorteosapi.security.JwtAuthFilter;
import com.lecherazo.sorteosapi.security.UsuarioDetailsService;

@Configuration
public class SecurityConfig {

    @Value("${app.cors.origins:http://localhost:5173}")
    private String corsOrigins;

    private final UsuarioDetailsService usuarioDetailsService;
    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(UsuarioDetailsService usuarioDetailsService, JwtAuthFilter jwtAuthFilter) {
        this.usuarioDetailsService = usuarioDetailsService;
        this.jwtAuthFilter = jwtAuthFilter;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.asList(corsOrigins.split(",")));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(usuarioDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // ---- Públicos ----
                .requestMatchers("/error", "/api/login", "/api/test").permitAll()
                .requestMatchers("/api/solicitar-recuperacion", "/api/confirmar-recuperacion").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/usuarios").permitAll()          // registro
                .requestMatchers("/uploads/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/sorteos", "/api/sorteos/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/configuracion").permitAll()      // datos para pagar

                // ---- Cliente autenticado ----
                .requestMatchers(HttpMethod.GET, "/api/boletos/mis-boletos").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/boletos/comprar/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/boletos/*/reportar-pago").authenticated()

                // ---- Solo administrador ----
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/usuarios", "/api/usuarios/**").hasRole("ADMIN")
                .requestMatchers("/api/boletos", "/api/boletos/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/sorteos", "/api/sorteos/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/sorteos/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/sorteos/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/configuracion").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/configuracion/qr").hasRole("ADMIN")

                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
