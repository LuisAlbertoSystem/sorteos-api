package com.lecherazo.sorteosapi.envivo;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class EnVivoController {

    private final AjustesService ajustes;

    public EnVivoController(AjustesService ajustes) {
        this.ajustes = ajustes;
    }

    /** Público: qué sala está al aire y cómo se ve la transmisión. */
    @GetMapping("/api/en-vivo")
    public EnVivoDTO enVivo() {
        return ajustes.publico();
    }

    @PutMapping("/api/admin/en-vivo")
    public EnVivoDTO cambiar(@RequestBody EnVivoCambioDTO cambio, Authentication auth) {
        return ajustes.cambiar(cambio, auth.getName());
    }
}
