package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.ConfiguracionPagoDTO;
import com.lecherazo.sorteosapi.dto.ConfiguracionPagoUpdateDTO;
import com.lecherazo.sorteosapi.service.ConfiguracionPagoService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/configuracion")
public class ConfiguracionPagoController {

    private final ConfiguracionPagoService service;

    public ConfiguracionPagoController(ConfiguracionPagoService service) {
        this.service = service;
    }

    @GetMapping
    public ConfiguracionPagoDTO obtener() {
        return service.obtener();
    }

    @PutMapping
    public ConfiguracionPagoDTO actualizar(@Valid @RequestBody ConfiguracionPagoUpdateDTO dto, Authentication auth) {
        return service.actualizar(dto, auth.getName());
    }

    @PostMapping("/qr")
    public ConfiguracionPagoDTO subirQr(@RequestParam("archivo") MultipartFile archivo, Authentication auth) {
        return service.subirQr(archivo, auth.getName());
    }
}
