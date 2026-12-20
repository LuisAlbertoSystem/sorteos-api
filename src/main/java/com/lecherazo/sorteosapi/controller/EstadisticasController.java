package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.EstadisticasDTO;
import com.lecherazo.sorteosapi.service.EstadisticasService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/estadisticas")
public class EstadisticasController {

    private final EstadisticasService estadisticasService;

    public EstadisticasController(EstadisticasService estadisticasService) {
        this.estadisticasService = estadisticasService;
    }

    @GetMapping
    public EstadisticasDTO obtener() {
        return estadisticasService.obtener();
    }
}
