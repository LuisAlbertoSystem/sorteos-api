package com.lecherazo.sorteosapi.gratis;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.security.ClienteIp;
import com.lecherazo.sorteosapi.security.LimitadorPeticiones;
import com.lecherazo.sorteosapi.service.SorteoService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
public class GratisController {

    private final ParticipacionGratisService servicio;
    private final SorteoService sorteoService;
    private final LimitadorPeticiones limitador;

    public GratisController(ParticipacionGratisService servicio, SorteoService sorteoService, LimitadorPeticiones limitador) {
        this.servicio = servicio;
        this.sorteoService = sorteoService;
        this.limitador = limitador;
    }

    /**
     * Público. El límite por IP es amplio a propósito: en el Perú muchos celulares salen a internet
     * por la misma IP de su operador, y en una transmisión entran todos a la vez.
     */
    @PostMapping("/api/sorteos/{id}/unirse")
    public UnirseRespuesta unirse(@PathVariable Long id, @RequestBody(required = false) UnirseDTO dto,
                                  Authentication auth, HttpServletRequest request) {
        limitador.verificar("unirse", ClienteIp.de(request), 240, Duration.ofMinutes(1));
        String correo = auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken) ? auth.getName() : null;
        return servicio.unirse(id, dto, correo);
    }

    /** Público: el código corto que se dice o se escanea en la transmisión. */
    @GetMapping("/api/codigo/{codigo}")
    public SorteoDTO porCodigo(@PathVariable String codigo) {
        return sorteoService.porCodigo(codigo);
    }
}
