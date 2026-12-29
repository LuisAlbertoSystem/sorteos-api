package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.FinalizarSorteoDTO;
import com.lecherazo.sorteosapi.dto.MapaDTO;
import com.lecherazo.sorteosapi.dto.SorteoCreateDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.dto.TableroDTO;
import com.lecherazo.sorteosapi.dto.VerificacionDTO;
import com.lecherazo.sorteosapi.service.CancelacionService;
import com.lecherazo.sorteosapi.service.SorteoService;
import com.lecherazo.sorteosapi.verificable.SorteoVerificableService;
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
    private final SorteoVerificableService verificableService;

    public SorteoController(SorteoService sorteoService, CancelacionService cancelacionService,
                            SorteoVerificableService verificableService) {
        this.sorteoService = sorteoService;
        this.cancelacionService = cancelacionService;
        this.verificableService = verificableService;
    }

    // ---- Público ----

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

    @GetMapping("/{id}/mapa")
    public MapaDTO mapa(@PathVariable Long id) {
        return sorteoService.mapa(id);
    }

    @GetMapping("/{id}/verificacion")
    public VerificacionDTO verificacion(@PathVariable Long id) {
        return sorteoService.verificacion(id);
    }

    // ---- Administrador ----

    @PostMapping
    public ResponseEntity<SorteoDTO> crear(@Valid @RequestBody SorteoCreateDTO dto, Authentication auth) {
        return ResponseEntity.status(201).body(sorteoService.crear(dto, auth.getName()));
    }

    @PutMapping("/{id}")
    public SorteoDTO actualizar(@PathVariable Long id, @Valid @RequestBody SorteoCreateDTO dto, Authentication auth) {
        return sorteoService.actualizar(id, dto, auth.getName());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id, Authentication auth) {
        sorteoService.eliminar(id, auth.getName());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/duplicar")
    public ResponseEntity<SorteoDTO> duplicar(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.status(201).body(sorteoService.duplicar(id, auth.getName()));
    }

    /** La Yapa: revela las posiciones extra ya sorteadas (solo administrador). */
    @PostMapping("/{id}/yapa")
    public SorteoDTO revelarYapa(@PathVariable Long id, Authentication auth) {
        return verificableService.revelarYapa(id, auth.getName());
    }

    @PostMapping("/{id}/cerrar")
    public SorteoDTO cerrar(@PathVariable Long id, Authentication auth) {
        return sorteoService.cerrar(id, auth.getName());
    }

    @PostMapping("/{id}/sortear")
    public SorteoDTO sortear(@PathVariable Long id, Authentication auth) {
        return verificableService.sortear(id, auth.getName());
    }

    @PostMapping("/{id}/finalizar")
    public SorteoDTO finalizar(@PathVariable Long id, @Valid @RequestBody FinalizarSorteoDTO dto, Authentication auth) {
        return sorteoService.finalizarManual(id, dto, auth.getName());
    }

    @PostMapping("/{id}/cancelar")
    public SorteoDTO cancelar(@PathVariable Long id, Authentication auth) {
        return cancelacionService.cancelar(id, auth.getName());
    }

    @PostMapping("/{id}/imagen")
    public SorteoDTO subirImagen(@PathVariable Long id, @RequestParam("archivo") MultipartFile archivo, Authentication auth) {
        return sorteoService.subirImagen(id, archivo, auth.getName());
    }
}
