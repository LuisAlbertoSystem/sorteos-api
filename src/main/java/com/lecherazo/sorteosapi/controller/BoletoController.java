package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.BoletoCreateDTO;
import com.lecherazo.sorteosapi.dto.BoletoDTO;
import com.lecherazo.sorteosapi.dto.CompraResponseDTO;
import com.lecherazo.sorteosapi.dto.ReportarPagoDTO;
import com.lecherazo.sorteosapi.service.BoletoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/boletos")
public class BoletoController {

    private final BoletoService boletoService;

    public BoletoController(BoletoService boletoService) {
        this.boletoService = boletoService;
    }

    @GetMapping
    public List<BoletoDTO> listar() {
        return boletoService.listarTodos();
    }

    @GetMapping("/{id}")
    public BoletoDTO buscarPorId(@PathVariable Long id) {
        return boletoService.buscarPorId(id);
    }

    @GetMapping("/sorteo/{sorteoId}")
    public List<BoletoDTO> listarPorSorteo(@PathVariable Long sorteoId) {
        return boletoService.listarPorSorteo(sorteoId);
    }

    @GetMapping("/mis-boletos")
    public List<BoletoDTO> misBoletos(Authentication authentication) {
        return boletoService.misBoletos(authentication.getName());
    }

    @GetMapping("/pendientes-confirmar")
    public List<BoletoDTO> pendientesDeConfirmar() {
        return boletoService.listarPendientesDeConfirmar();
    }

    @PostMapping
    public ResponseEntity<BoletoDTO> crear(@Valid @RequestBody BoletoCreateDTO dto) {
        BoletoDTO creado = boletoService.crear(dto);
        return ResponseEntity.status(201).body(creado);
    }

    @PostMapping("/comprar/{sorteoId}")
    public CompraResponseDTO comprar(@PathVariable Long sorteoId, Authentication authentication) {
        return boletoService.comprar(sorteoId, authentication.getName());
    }

    @PostMapping("/{id}/reportar-pago")
    public BoletoDTO reportarPago(@PathVariable Long id, @Valid @RequestBody ReportarPagoDTO dto,
                                   Authentication authentication) {
        return boletoService.reportarPago(id, authentication.getName(), dto);
    }

    @PostMapping("/{id}/confirmar-pago")
    public BoletoDTO confirmarPago(@PathVariable Long id) {
        return boletoService.confirmarPago(id);
    }

    @PostMapping("/{id}/liberar")
    public BoletoDTO liberar(@PathVariable Long id) {
        return boletoService.liberarReserva(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        boletoService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}