package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.FinalizarSorteoDTO;
import com.lecherazo.sorteosapi.dto.SorteoCreateDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.dto.TableroDTO;
import com.lecherazo.sorteosapi.service.AuditoriaService;
import com.lecherazo.sorteosapi.service.CancelacionService;
import com.lecherazo.sorteosapi.service.SorteoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/sorteos")
public class SorteoController {

    private final SorteoService sorteoService;
    private final CancelacionService cancelacionService;
    private final AuditoriaService auditoriaService;

    public SorteoController(SorteoService sorteoService, CancelacionService cancelacionService,
                            AuditoriaService auditoriaService) {
        this.sorteoService = sorteoService;
        this.cancelacionService = cancelacionService;
        this.auditoriaService = auditoriaService;
    }

    @GetMapping
    public List<SorteoDTO> listar() {
        return sorteoService.listarTodos();
    }

    @GetMapping("/{id}")
    public SorteoDTO buscarPorId(@PathVariable Long id) {
        return sorteoService.buscarPorId(id);
    }

    @GetMapping("/{id}/tablero")
    public List<TableroDTO> tablero(@PathVariable Long id) {
        return sorteoService.tablero(id);
    }

    @PostMapping
    public ResponseEntity<SorteoDTO> crear(@Valid @RequestBody SorteoCreateDTO dto, Authentication auth) {
        SorteoDTO creado = sorteoService.crear(dto);
        auditoriaService.registrar(auth.getName(), "SORTEO_CREADO", creado.getId() + " " + creado.getTitulo());
        return ResponseEntity.status(201).body(creado);
    }

    @PutMapping("/{id}")
    public SorteoDTO actualizar(@PathVariable Long id, @Valid @RequestBody SorteoCreateDTO dto, Authentication auth) {
        SorteoDTO s = sorteoService.actualizar(id, dto);
        auditoriaService.registrar(auth.getName(), "SORTEO_EDITADO", id + " " + s.getTitulo());
        return s;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id, Authentication auth) {
        sorteoService.eliminar(id);
        auditoriaService.registrar(auth.getName(), "SORTEO_ELIMINADO", "id " + id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/cancelar")
    public SorteoDTO cancelar(@PathVariable Long id, Authentication auth) {
        return cancelacionService.cancelar(id, auth.getName());
    }

    @PostMapping("/{id}/imagen")
    public SorteoDTO subirImagen(@PathVariable Long id, @RequestParam("archivo") MultipartFile archivo) {
        return sorteoService.subirImagen(id, archivo);
    }

    @PostMapping("/{id}/finalizar")
    public SorteoDTO finalizar(@PathVariable Long id, @Valid @RequestBody FinalizarSorteoDTO dto, Authentication auth) {
        SorteoDTO s = sorteoService.finalizar(id, dto);
        auditoriaService.registrar(auth.getName(), "SORTEO_FINALIZADO",
                id + " " + s.getTitulo() + " ganador nº " + dto.getNumeroGanador() + " (" + s.getGanadorNombre() + ")");
        return s;
    }
}
