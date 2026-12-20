package com.lecherazo.sorteosapi.controller;

import com.lecherazo.sorteosapi.dto.BoletoCreateDTO;
import com.lecherazo.sorteosapi.dto.BoletoDTO;
import com.lecherazo.sorteosapi.dto.CompraResponseDTO;
import com.lecherazo.sorteosapi.dto.ReportarPagoDTO;
import com.lecherazo.sorteosapi.service.AuditoriaService;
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
    private final AuditoriaService auditoriaService;

    public BoletoController(BoletoService boletoService, AuditoriaService auditoriaService) {
        this.boletoService = boletoService;
        this.auditoriaService = auditoriaService;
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
        return ResponseEntity.status(201).body(boletoService.crear(dto));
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
    public BoletoDTO confirmarPago(@PathVariable Long id, Authentication authentication) {
        BoletoDTO b = boletoService.confirmarPago(id);
        auditoriaService.registrar(authentication.getName(), "PAGO_CONFIRMADO",
                "boleto " + id + " número " + b.getNumero() + " de " + b.getUsuarioCorreo() + " (" + b.getCodigoPago() + ")");
        return b;
    }

    @PostMapping("/{id}/liberar")
    public BoletoDTO liberar(@PathVariable Long id, Authentication authentication) {
        BoletoDTO b = boletoService.liberarReserva(id);
        auditoriaService.registrar(authentication.getName(), "RESERVA_LIBERADA",
                "boleto " + id + " número " + b.getNumero() + " del sorteo " + b.getSorteoTitulo());
        return b;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id, Authentication authentication) {
        boletoService.eliminar(id);
        auditoriaService.registrar(authentication.getName(), "BOLETO_ELIMINADO", "boleto " + id);
        return ResponseEntity.noContent().build();
    }
}
