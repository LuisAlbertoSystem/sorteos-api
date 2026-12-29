package com.lecherazo.sorteosapi.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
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
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.lecherazo.sorteosapi.security.JwtAuthFilter;
import com.lecherazo.sorteosapi.security.RespuestasSeguridad;
import com.lecherazo.sorteosapi.security.UsuarioDetailsService;

@Configuration
public class SecurityConfig {

    @Value("${app.cors.origins:http://localhost:5173}")
    private String corsOrigins;

    private final UsuarioDetailsService usuarioDetailsService;
    private final JwtAuthFilter jwtAuthFilter;
    private final RespuestasSeguridad respuestas;

    public SecurityConfig(UsuarioDetailsService usuarioDetailsService, JwtAuthFilter jwtAuthFilter,
                          RespuestasSeguridad respuestas) {
        this.usuarioDetailsService = usuarioDetailsService;
        this.jwtAuthFilter = jwtAuthFilter;
        this.respuestas = respuestas;
    }

    /** El filtro JWT solo va dentro de la cadena de seguridad, no como filtro suelto del contenedor. */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterRegistration(JwtAuthFilter filtro) {
        FilterRegistrationBean<JwtAuthFilter> registro = new FilterRegistrationBean<>(filtro);
        registro.setEnabled(false);
        return registro;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream(corsOrigins.split(",")).map(String::trim).toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Retry-After", "Content-Disposition"));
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
            .exceptionHandling(eh -> eh
                .authenticationEntryPoint(respuestas.sinSesion())
                .accessDeniedHandler(respuestas.sinPermiso()))
            .authorizeHttpRequests(auth -> auth
                // ---- Públicos ----
                .requestMatchers("/error", "/api/login", "/api/test", "/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers("/api/solicitar-recuperacion", "/api/confirmar-recuperacion").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/usuarios").permitAll()          // registro
                .requestMatchers("/uploads/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/sorteos", "/api/sorteos/*", "/api/sorteos/*/tablero",
                        "/api/sorteos/*/mapa", "/api/sorteos/*/verificacion", "/api/sorteos/*/sala").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/sorteos/*/sala/reaccion").permitAll() // sala en vivo, con límite por IP
                .requestMatchers(HttpMethod.POST, "/api/sorteos/*/unirse").permitAll()         // sala gratuita: alias, sin cuenta
                .requestMatchers(HttpMethod.GET, "/api/codigo/*", "/api/en-vivo", "/api/ganadores").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/configuracion").permitAll()      // datos para pagar

                // ---- Cliente autenticado (van ANTES de la regla de administrador de /api/boletos/**) ----
                .requestMatchers(HttpMethod.GET, "/api/boletos/mis-boletos").authenticated()
                // Un invitado (alias sin cuenta) solo ve sus números: no compra, no paga ni edita una cuenta
                .requestMatchers(HttpMethod.POST, "/api/boletos/comprar/*").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/boletos/reportar-pago").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/boletos/comprobante").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/boletos/*/reportar-pago").hasAnyRole("CLIENTE", "ADMIN")
                .requestMatchers("/api/cuenta", "/api/cuenta/**").hasAnyRole("CLIENTE", "ADMIN")

                // ---- Solo administrador ----
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/usuarios", "/api/usuarios/**").hasRole("ADMIN")
                .requestMatchers("/api/boletos", "/api/boletos/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/sorteos", "/api/sorteos/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/sorteos/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/sorteos/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/configuracion").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/configuracion/qr").hasRole("ADMIN")

                .anyRequest().hasAnyRole("CLIENTE", "ADMIN")
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
