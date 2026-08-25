package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.FinalizarSorteoDTO;
import com.lecherazo.sorteosapi.dto.SorteoCreateDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.service.SorteoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/sorteos")
public class SorteoController {

    private final SorteoService sorteoService;

    public SorteoController(SorteoService sorteoService) {
        this.sorteoService = sorteoService;
    }

    @PostMapping("/{id}/imagen")
    public SorteoDTO subirImagen(@PathVariable Long id, @RequestParam("archivo") MultipartFile archivo) {
    return sorteoService.subirImagen(id, archivo);
    }

    @GetMapping
    public List<SorteoDTO> listar() {
        return sorteoService.listarTodos();
    }

    @PostMapping("/{id}/finalizar")
    public SorteoDTO finalizar(@PathVariable Long id, @Valid @RequestBody FinalizarSorteoDTO dto) {
    return sorteoService.finalizar(id, dto);
    }
    

    @GetMapping("/{id}")
    public SorteoDTO buscarPorId(@PathVariable Long id) {
        return sorteoService.buscarPorId(id);
    }

    @PostMapping
    public ResponseEntity<SorteoDTO> crear(@Valid @RequestBody SorteoCreateDTO dto) {
        SorteoDTO creado = sorteoService.crear(dto);
        return ResponseEntity.status(201).body(creado);
    }

    @PutMapping("/{id}")
    public SorteoDTO actualizar(@PathVariable Long id, @Valid @RequestBody SorteoCreateDTO dto) {
        return sorteoService.actualizar(id, dto);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        sorteoService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}