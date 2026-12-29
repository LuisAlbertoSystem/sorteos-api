package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.BoletoCreateDTO;
import com.lecherazo.sorteosapi.dto.BoletoDTO;
import com.lecherazo.sorteosapi.dto.CompraRequestDTO;
import com.lecherazo.sorteosapi.dto.CompraResponseDTO;
import com.lecherazo.sorteosapi.dto.ReportarPagoDTO;
import com.lecherazo.sorteosapi.dto.ReportarPagoVariosDTO;
import com.lecherazo.sorteosapi.security.LimitadorPeticiones;
import com.lecherazo.sorteosapi.service.BoletoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/boletos")
public class BoletoController {

    private final BoletoService boletoService;
    private final LimitadorPeticiones limitador;

    public BoletoController(BoletoService boletoService, LimitadorPeticiones limitador) {
        this.boletoService = boletoService;
        this.limitador = limitador;
    }

    // ---- Administrador ----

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

    @GetMapping("/pendientes-confirmar")
    public List<BoletoDTO> pendientesDeConfirmar() {
        return boletoService.listarPendientesDeConfirmar();
    }

    @PostMapping
    public ResponseEntity<BoletoDTO> crear(@Valid @RequestBody BoletoCreateDTO dto, Authentication authentication) {
        return ResponseEntity.status(201).body(boletoService.crear(dto, authentication.getName()));
    }

    @PostMapping("/{id}/confirmar-pago")
    public BoletoDTO confirmarPago(@PathVariable Long id, Authentication authentication) {
        return boletoService.confirmarPagos(List.of(id), authentication.getName()).get(0);
    }

    @PostMapping("/{id}/liberar")
    public BoletoDTO liberar(@PathVariable Long id, Authentication authentication) {
        return boletoService.liberarReservas(List.of(id), authentication.getName()).get(0);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id, Authentication authentication) {
        boletoService.eliminar(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    // ---- Cliente autenticado ----

    @GetMapping("/mis-boletos")
    public List<BoletoDTO> misBoletos(Authentication authentication) {
        return boletoService.misBoletos(authentication.getName());
    }

    @PostMapping("/comprar/{sorteoId}")
    public CompraResponseDTO comprar(@PathVariable Long sorteoId, @Valid @RequestBody(required = false) CompraRequestDTO cuerpo,
                                     Authentication authentication) {
        limitador.verificar("comprar", authentication.getName(), 20, Duration.ofMinutes(10));
        return boletoService.comprar(sorteoId, authentication.getName(), cuerpo);
    }

    @PostMapping("/reportar-pago")
    public List<BoletoDTO> reportarPago(@Valid @RequestBody ReportarPagoVariosDTO dto, Authentication authentication) {
        limitarPagos(authentication);
        return boletoService.reportarPago(authentication.getName(), dto.getBoletoIds(), dto.getCodigoPago());
    }

    @PostMapping("/{id}/reportar-pago")
    public BoletoDTO reportarPagoUno(@PathVariable Long id, @Valid @RequestBody ReportarPagoDTO dto,
                                     Authentication authentication) {
        limitarPagos(authentication);
        return boletoService.reportarPago(authentication.getName(), List.of(id), dto.getCodigoPago()).get(0);
    }

    @PostMapping(value = "/comprobante", consumes = "multipart/form-data")
    public List<BoletoDTO> comprobante(@RequestParam("archivo") MultipartFile archivo,
                                       @RequestParam("boletoIds") List<Long> boletoIds,
                                       Authentication authentication) {
        limitarPagos(authentication);
        return boletoService.guardarComprobante(authentication.getName(), boletoIds, archivo);
    }

    private void limitarPagos(Authentication authentication) {
        limitador.verificar("pago", authentication.getName(), 20, Duration.ofMinutes(10));
    }
}
