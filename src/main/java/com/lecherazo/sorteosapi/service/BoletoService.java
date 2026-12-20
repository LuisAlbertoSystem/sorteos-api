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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

@Service
public class BoletoService {

    private static final Logger log = LoggerFactory.getLogger(BoletoService.class);

    private final BoletoRepository boletoRepository;
    private final EmailService emailService;
    private final SorteoRepository sorteoRepository;
    private final UsuarioRepository usuarioRepository;
    private final Random random = new Random();

    public BoletoService(BoletoRepository boletoRepository, SorteoRepository sorteoRepository,
                         UsuarioRepository usuarioRepository, EmailService emailService) {
        this.emailService = emailService;
        this.boletoRepository = boletoRepository;
        this.sorteoRepository = sorteoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    public List<BoletoDTO> listarTodos() {
        return boletoRepository.findAll().stream().map(BoletoDTO::fromEntity).toList();
    }

    public BoletoDTO buscarPorId(Long id) {
        return BoletoDTO.fromEntity(buscarEntidad(id));
    }

    public List<BoletoDTO> listarPorSorteo(Long sorteoId) {
        return boletoRepository.findBySorteoId(sorteoId).stream().map(BoletoDTO::fromEntity).toList();
    }

    public List<BoletoDTO> misBoletos(String correo) {
        return boletoRepository.findByUsuarioCorreo(correo).stream().map(BoletoDTO::fromEntity).toList();
    }

    /** Reservas con código de operación reportado, esperando confirmación del administrador. */
    public List<BoletoDTO> listarPendientesDeConfirmar() {
        return boletoRepository.findByEstadoAndCodigoPagoIsNotNull(Boleto.Estado.RESERVADO)
                .stream().map(BoletoDTO::fromEntity).toList();
    }

    @Transactional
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
        return BoletoDTO.fromEntity(boletoRepository.save(boleto));
    }

    @Transactional
    public void eliminar(Long id) {
        Boleto boleto = buscarEntidad(id);
        if (boleto.getEstado() == Boleto.Estado.VENDIDO) {
            throw new RuntimeException("No se puede eliminar un boleto que ya fue vendido");
        }
        boletoRepository.delete(boleto);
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
                sorteo.getPrecioPorNumero(),
                "Tu número " + guardado.getNumero() + " está reservado por 60 minutos. Paga S/ "
                        + sorteo.getPrecioPorNumero() + " por Yape o Plin y reporta tu código de operación."
        );
    }

    @Transactional
    public BoletoDTO reportarPago(Long boletoId, String correoUsuario, ReportarPagoDTO dto) {
        Boleto boleto = buscarEntidad(boletoId);

        if (boleto.getUsuario() == null || !boleto.getUsuario().getCorreo().equals(correoUsuario)) {
            throw new RuntimeException("Este boleto no te pertenece");
        }
        if (boleto.getEstado() != Boleto.Estado.RESERVADO) {
            throw new RuntimeException("Este boleto no está en estado de reserva pendiente de pago");
        }

        String codigo = dto.getCodigoPago().trim();
        if (!codigo.matches("\\d{6}")) {
            throw new RuntimeException("El código de operación debe tener 6 dígitos numéricos");
        }
        // Un mismo comprobante no puede servir para dos números
        if (boletoRepository.existsByCodigoPago(codigo)) {
            throw new RuntimeException("Ese código de operación ya fue reportado en otra compra");
        }

        boleto.setCodigoPago(codigo);
        return BoletoDTO.fromEntity(boletoRepository.save(boleto));
    }

    @Transactional
    public BoletoDTO confirmarPago(Long boletoId) {
        Boleto boleto = buscarEntidad(boletoId);

        if (boleto.getEstado() != Boleto.Estado.RESERVADO) {
            throw new RuntimeException("Este boleto no está reservado");
        }
        if (boleto.getCodigoPago() == null || boleto.getCodigoPago().isBlank()) {
            throw new RuntimeException("Este boleto no tiene un código de pago reportado todavía");
        }

        boleto.setEstado(Boleto.Estado.VENDIDO);
        Boleto confirmado = boletoRepository.save(boleto);
        notificarPagoConfirmado(confirmado);
        return BoletoDTO.fromEntity(confirmado);
    }

    @Transactional
    public BoletoDTO liberarReserva(Long boletoId) {
        Boleto boleto = buscarEntidad(boletoId);

        if (boleto.getEstado() == Boleto.Estado.VENDIDO) {
            throw new RuntimeException("No se puede liberar un boleto que ya fue vendido");
        }

        boleto.setEstado(Boleto.Estado.DISPONIBLE);
        boleto.setUsuario(null);
        boleto.setFechaCompra(null);
        boleto.setCodigoPago(null);
        return BoletoDTO.fromEntity(boletoRepository.save(boleto));
    }

    // Un fallo de correo no debe deshacer la confirmación del pago
    private void notificarPagoConfirmado(Boleto b) {
        try {
            String cuerpo = "¡Hola " + b.getUsuario().getNombre() + "!\n\n" +
                    "Confirmamos tu pago. Tu número " + b.getNumero() + " ya está participando en el sorteo \"" +
                    b.getSorteo().getTitulo() + "\".\n\n" +
                    "Te avisaremos por este correo si tu número resulta ganador. ¡Mucha suerte!";
            emailService.enviar(b.getUsuario().getCorreo(), "Pago confirmado - número " + b.getNumero(), cuerpo);
        } catch (Exception e) {
            log.warn("No se pudo enviar el correo de pago confirmado del boleto {}: {}", b.getId(), e.getMessage());
        }
    }

    private Boleto buscarEntidad(Long id) {
        return boletoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Boleto no encontrado con id " + id));
    }
}
