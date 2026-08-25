package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.BoletoCreateDTO;
import com.lecherazo.sorteosapi.dto.BoletoDTO;
import com.lecherazo.sorteosapi.dto.CompraResponseDTO;
import com.lecherazo.sorteosapi.dto.ReportarPagoDTO;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

@Service
public class BoletoService {

    private final BoletoRepository boletoRepository;
    private final SorteoRepository sorteoRepository;
    private final UsuarioRepository usuarioRepository;
    private final Random random = new Random();

    public BoletoService(BoletoRepository boletoRepository, SorteoRepository sorteoRepository,
                          UsuarioRepository usuarioRepository) {
        this.boletoRepository = boletoRepository;
        this.sorteoRepository = sorteoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    public List<BoletoDTO> listarTodos() {
        return boletoRepository.findAll().stream().map(BoletoDTO::fromEntity).toList();
    }

    public BoletoDTO buscarPorId(Long id) {
        Boleto boleto = boletoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Boleto no encontrado con id " + id));
        return BoletoDTO.fromEntity(boleto);
    }

    public List<BoletoDTO> listarPorSorteo(Long sorteoId) {
        return boletoRepository.findBySorteoId(sorteoId).stream().map(BoletoDTO::fromEntity).toList();
    }

    public List<BoletoDTO> misBoletos(String correo) {
        return boletoRepository.findByUsuarioCorreo(correo).stream().map(BoletoDTO::fromEntity).toList();
    }

    public List<BoletoDTO> listarPendientesDeConfirmar() {
        return boletoRepository.findByEstadoAndCodigoPagoIsNotNull(Boleto.Estado.RESERVADO)
                .stream().map(BoletoDTO::fromEntity).toList();
    }

    public BoletoDTO crear(BoletoCreateDTO dto) {
        Sorteo sorteo = sorteoRepository.findById(dto.getSorteoId())
                .orElseThrow(() -> new RuntimeException("Sorteo no encontrado con id " + dto.getSorteoId()));

        if (boletoRepository.existsBySorteoIdAndNumero(dto.getSorteoId(), dto.getNumero())) {
            throw new RuntimeException("El número " + dto.getNumero() + " ya existe en este sorteo");
        }

        Boleto boleto = new Boleto();
        boleto.setNumero(dto.getNumero());
        boleto.setSorteo(sorteo);
        boleto.setEstado(Boleto.Estado.DISPONIBLE);

        Boleto guardado = boletoRepository.save(boleto);
        return BoletoDTO.fromEntity(guardado);
    }

    public void eliminar(Long id) {
        if (!boletoRepository.existsById(id)) {
            throw new RuntimeException("Boleto no encontrado con id " + id);
        }
        boletoRepository.deleteById(id);
    }

    @Transactional
    public CompraResponseDTO comprar(Long sorteoId, String correoUsuario) {
        Sorteo sorteo = sorteoRepository.findById(sorteoId)
                .orElseThrow(() -> new RuntimeException("Sorteo no encontrado con id " + sorteoId));

        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO) {
            throw new RuntimeException("Este sorteo ya no está activo");
        }

        Usuario usuario = usuarioRepository.findByCorreo(correoUsuario)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

        List<Boleto> disponibles = boletoRepository.buscarDisponiblesConBloqueo(sorteoId);

        if (disponibles.isEmpty()) {
            throw new RuntimeException("Ya no quedan números disponibles en este sorteo");
        }

        Boleto elegido = disponibles.get(random.nextInt(disponibles.size()));

        elegido.setEstado(Boleto.Estado.RESERVADO);
        elegido.setUsuario(usuario);
        elegido.setFechaCompra(LocalDateTime.now());

        Boleto guardado = boletoRepository.save(elegido);

        return new CompraResponseDTO(
                guardado.getId(),
                guardado.getNumero(),
                sorteo.getTitulo(),
                "Te reservamos el número " + guardado.getNumero() + ". Paga por Yape/Plin y reporta tu código para confirmarlo."
        );
    }

    @Transactional
    public BoletoDTO reportarPago(Long boletoId, String correoUsuario, ReportarPagoDTO dto) {
        Boleto boleto = boletoRepository.findById(boletoId)
                .orElseThrow(() -> new RuntimeException("Boleto no encontrado con id " + boletoId));

        if (boleto.getUsuario() == null || !boleto.getUsuario().getCorreo().equals(correoUsuario)) {
            throw new RuntimeException("Este boleto no te pertenece");
        }

        if (boleto.getEstado() != Boleto.Estado.RESERVADO) {
            throw new RuntimeException("Este boleto no está en estado de reserva pendiente de pago");
        }

        boleto.setCodigoPago(dto.getCodigoPago());
        Boleto guardado = boletoRepository.save(boleto);
        return BoletoDTO.fromEntity(guardado);
    }

    @Transactional
    public BoletoDTO confirmarPago(Long boletoId) {
        Boleto boleto = boletoRepository.findById(boletoId)
                .orElseThrow(() -> new RuntimeException("Boleto no encontrado con id " + boletoId));

        if (boleto.getEstado() != Boleto.Estado.RESERVADO) {
            throw new RuntimeException("Este boleto no está reservado");
        }

        if (boleto.getCodigoPago() == null || boleto.getCodigoPago().isBlank()) {
            throw new RuntimeException("Este boleto no tiene un código de pago reportado todavía");
        }

        boleto.setEstado(Boleto.Estado.VENDIDO);
        Boleto guardado = boletoRepository.save(boleto);
        return BoletoDTO.fromEntity(guardado);
    }

    @Transactional
    public BoletoDTO liberarReserva(Long boletoId) {
        Boleto boleto = boletoRepository.findById(boletoId)
                .orElseThrow(() -> new RuntimeException("Boleto no encontrado con id " + boletoId));

        if (boleto.getEstado() == Boleto.Estado.VENDIDO) {
            throw new RuntimeException("No se puede liberar un boleto que ya fue vendido");
        }

        boleto.setEstado(Boleto.Estado.DISPONIBLE);
        boleto.setUsuario(null);
        boleto.setFechaCompra(null);
        boleto.setCodigoPago(null);

        Boleto guardado = boletoRepository.save(boleto);
        return BoletoDTO.fromEntity(guardado);
    }
}