package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.BoletoDTO;
import com.lecherazo.sorteosapi.dto.BoletoIdsDTO;
import com.lecherazo.sorteosapi.service.BoletoService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Solo ADMIN (regla /api/admin/** en SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class PagosAdminController {

    private final BoletoService boletoService;

    public PagosAdminController(BoletoService boletoService) {
        this.boletoService = boletoService;
    }

    @PostMapping("/pagos/confirmar")
    public List<BoletoDTO> confirmar(@Valid @RequestBody BoletoIdsDTO dto, Authentication auth) {
        return boletoService.confirmarPagos(dto.getBoletoIds(), auth.getName());
    }

    @PostMapping("/pagos/liberar")
    public List<BoletoDTO> liberar(@Valid @RequestBody BoletoIdsDTO dto, Authentication auth) {
        return boletoService.liberarReservas(dto.getBoletoIds(), auth.getName());
    }

    @GetMapping("/boletos/{id}/comprobante")
    public ResponseEntity<byte[]> comprobante(@PathVariable Long id) {
        BoletoService.Comprobante c = boletoService.comprobante(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(c.tipo()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(c.datos());
    }
}
