package com.lecherazo.sorteosapi.sala;

import com.lecherazo.sorteosapi.exception.ReglaNegocio;
import com.lecherazo.sorteosapi.security.ClienteIp;
import com.lecherazo.sorteosapi.security.LimitadorPeticiones;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;
import java.util.regex.Pattern;

/** Sala en vivo, pública: se puede mirar y reaccionar sin cuenta. */
@RestController
@RequestMapping("/api/sorteos/{id}/sala")
public class SalaController {

    private static final Pattern VISITANTE = Pattern.compile("[A-Za-z0-9-]{8,40}");

    private final SalaService salaService;
    private final LimitadorPeticiones limitador;

    public SalaController(SalaService salaService, LimitadorPeticiones limitador) {
        this.salaService = salaService;
        this.limitador = limitador;
    }

    /** @param v identificador al azar del navegador, solo para contar espectadores */
    @GetMapping
    public SalaDTO sala(@PathVariable Long id, @RequestParam(name = "v", required = false) String v,
                        HttpServletRequest request) {
        limitador.verificar("sala", ClienteIp.de(request), 120, Duration.ofMinutes(1));
        String visitante = v != null && VISITANTE.matcher(v).matches() ? v : null;
        return salaService.sala(id, visitante);
    }

    @PostMapping("/reaccion")
    public ResponseEntity<Void> reaccionar(@PathVariable Long id, @RequestBody Map<String, String> cuerpo,
                                           HttpServletRequest request) {
        limitador.verificar("sala-reaccion", ClienteIp.de(request), 40, Duration.ofMinutes(1));
        String tipo = cuerpo == null ? null : cuerpo.get("tipo");
        if (tipo == null || !SalaEnVivo.TIPOS.contains(tipo)) {
            throw new ReglaNegocio("Reacción no permitida");
        }
        salaService.reaccionar(id, tipo);
        return ResponseEntity.noContent().build();
    }
}
