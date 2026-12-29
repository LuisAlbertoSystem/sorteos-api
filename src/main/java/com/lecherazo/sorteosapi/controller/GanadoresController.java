package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.GanadoresDTO;
import com.lecherazo.sorteosapi.service.SorteoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Muro público de ganadores: nombre abreviado, número y enlace para comprobar cada sorteo. */
@RestController
public class GanadoresController {

    private final SorteoService sorteoService;

    public GanadoresController(SorteoService sorteoService) {
        this.sorteoService = sorteoService;
    }

    @GetMapping("/api/ganadores")
    public List<GanadoresDTO> ganadores(@RequestParam(defaultValue = "24") int limite) {
        return sorteoService.ganadores(limite);
    }
}
