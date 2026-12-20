package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.DevolucionDTO;
import com.lecherazo.sorteosapi.model.RegistroAuditoria;
import com.lecherazo.sorteosapi.service.AuditoriaService;
import com.lecherazo.sorteosapi.service.FinanzasService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Solo ADMIN (regla /api/admin/** en SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class FinanzasController {

    private final FinanzasService finanzasService;
    private final AuditoriaService auditoriaService;

    public FinanzasController(FinanzasService finanzasService, AuditoriaService auditoriaService) {
        this.finanzasService = finanzasService;
        this.auditoriaService = auditoriaService;
    }

    @GetMapping("/devoluciones")
    public List<DevolucionDTO> devoluciones() {
        return finanzasService.devoluciones();
    }

    @PostMapping("/devoluciones/{id}/realizar")
    public DevolucionDTO realizar(@PathVariable Long id, Authentication auth) {
        return finanzasService.marcarRealizada(id, auth.getName());
    }

    @GetMapping("/auditoria")
    public List<RegistroAuditoria> auditoria() {
        return auditoriaService.ultimos();
    }

    @GetMapping("/reportes/ventas.csv")
    public ResponseEntity<byte[]> ventasCsv() {
        byte[] csv = finanzasService.reporteVentasCsv().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=ventas.csv")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv);
    }
}
