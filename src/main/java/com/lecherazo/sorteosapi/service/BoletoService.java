package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.BoletoCreateDTO;
import com.lecherazo.sorteosapi.dto.BoletoDTO;
import com.lecherazo.sorteosapi.dto.CompraRequestDTO;
import com.lecherazo.sorteosapi.dto.CompraResponseDTO;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.exception.Prohibido;
import com.lecherazo.sorteosapi.exception.ReglaNegocio;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.model.ResultadoSorteo;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.ResultadoSorteoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class BoletoService {

    private static final Pattern CODIGO_VALIDO = Pattern.compile("^[A-Z0-9]{6,20}$");

    private final BoletoRepository boletoRepository;
    private final EmailService emailService;
    private final SorteoRepository sorteoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final AlmacenImagenes almacenImagenes;
    private final Clock reloj;
    private final int minutosReserva;
    private final int maxSinPagar;
    private final ResultadoSorteoRepository resultadoRepository;

    public BoletoService(BoletoRepository boletoRepository, SorteoRepository sorteoRepository,
                         UsuarioRepository usuarioRepository, EmailService emailService,
                         AuditoriaService auditoriaService, AlmacenImagenes almacenImagenes, Clock reloj,
                         @Value("${app.reserva.minutos-expiracion:60}") int minutosReserva,
                         @Value("${app.reserva.max-sin-pagar:10}") int maxSinPagar,
                         ResultadoSorteoRepository resultadoRepository) {
        this.resultadoRepository = resultadoRepository;
        this.emailService = emailService;
        this.boletoRepository = boletoRepository;
        this.sorteoRepository = sorteoRepository;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
        this.almacenImagenes = almacenImagenes;
        this.reloj = reloj;
        this.minutosReserva = minutosReserva;
        this.maxSinPagar = maxSinPagar;
    }

    // ------------------------------------------------------------------ consultas

    @Transactional(readOnly = true)
    public List<BoletoDTO> listarTodos() {
        return aDtos(boletoRepository.listarTodosConDetalle());
    }

    @Transactional(readOnly = true)
    public BoletoDTO buscarPorId(Long id) {
        return aDto(boletoRepository.buscarConDetalle(id)
                .orElseThrow(() -> new NoEncontrado("Boleto no encontrado con id " + id)));
    }

    @Transactional(readOnly = true)
    public List<BoletoDTO> listarPorSorteo(Long sorteoId) {
        return aDtos(boletoRepository.listarPorSorteoConDetalle(sorteoId));
    }

    @Transactional(readOnly = true)
    public List<BoletoDTO> misBoletos(String correo) {
        Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(correo)
                .orElseThrow(() -> new NoEncontrado("Usuario no encontrado"));
        return aDtos(boletoRepository.listarDelUsuario(usuario.getId()));
    }

    /** Reservas con código de operación reportado, esperando confirmación del administrador. */
    @Transactional(readOnly = true)
    public List<BoletoDTO> listarPendientesDeConfirmar() {
        return aDtos(boletoRepository.listarPendientesDeConfirmar());
    }

    // ------------------------------------------------------------------ administración de boletos sueltos

    @Transactional
    public BoletoDTO crear(BoletoCreateDTO dto, String correoAdmin) {
        Sorteo sorteo = sorteoRepository.buscarConBloqueoCompartido(dto.getSorteoId())
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + dto.getSorteoId()));
        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO) {
            throw new Conflicto("Solo se pueden agregar números a sorteos activos");
        }
        if (dto.getNumero() >= sorteo.getTotalNumeros()) {
            throw new ReglaNegocio("El número debe estar entre 0 y " + (sorteo.getTotalNumeros() - 1));
        }
        if (boletoRepository.existsBySorteoIdAndNumero(dto.getSorteoId(), dto.getNumero())) {
            throw new Conflicto("El número " + dto.getNumero() + " ya existe en este sorteo");
        }

        Boleto boleto = new Boleto();
        boleto.setNumero(dto.getNumero());
        boleto.setSorteo(sorteo);
        boleto.setEstado(Boleto.Estado.DISPONIBLE);
        Boleto guardado = boletoRepository.save(boleto);
        auditoriaService.registrar(correoAdmin, "BOLETO_CREADO", "sorteo " + sorteo.getId() + " número " + dto.getNumero());
        return aDto(guardado);
    }

    @Transactional
    public void eliminar(Long id, String correoAdmin) {
        Boleto boleto = boletoRepository.bloquearPorIds(List.of(id)).stream().findFirst()
                .orElseThrow(() -> new NoEncontrado("Boleto no encontrado con id " + id));
        if (boleto.getEstado() == Boleto.Estado.VENDIDO) {
            throw new Conflicto("No se puede eliminar un boleto que ya fue vendido");
        }
        boletoRepository.delete(boleto);
        auditoriaService.registrar(correoAdmin, "BOLETO_ELIMINADO", "boleto " + id + " número " + boleto.getNumero());
    }

    // ------------------------------------------------------------------ compra

    /**
     * Reserva números para el usuario. Orden de bloqueos (el mismo en todo el servicio, para no cruzarse):
     * sorteo (compartido) → usuario → números. Bloquear al usuario hace atómicos sus límites.
     */
    @Transactional
    public CompraResponseDTO comprar(Long sorteoId, String correoUsuario, CompraRequestDTO req) {
        Sorteo sorteo = sorteoRepository.buscarConBloqueoCompartido(sorteoId)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + sorteoId));
        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO) {
            throw new Conflicto("Este sorteo ya no está activo");
        }
        if (sorteo.getAcceso() == Sorteo.Acceso.GRATIS) {
            throw new Conflicto("Esta sala es gratuita: entra con tu alias, sin comprar");
        }
        Usuario usuario = usuarioRepository.buscarPorCorreoConBloqueo(correoUsuario)
                .orElseThrow(() -> new NoEncontrado("Usuario no encontrado"));

        List<Integer> pedidos = req != null && req.getNumeros() != null && !req.getNumeros().isEmpty() ? req.getNumeros() : null;
        int cantidad;
        if (pedidos != null) {
            if (new HashSet<>(pedidos).size() != pedidos.size()) {
                throw new ReglaNegocio("Hay números repetidos en tu elección");
            }
            if (req.getCantidad() != null && req.getCantidad() != pedidos.size()) {
                throw new ReglaNegocio("La cantidad no coincide con los números elegidos");
            }
            cantidad = pedidos.size();
        } else {
            cantidad = req != null && req.getCantidad() != null ? req.getCantidad() : 1;
        }

        long tiene = boletoRepository.contarDelUsuarioEnSorteo(usuario.getId(), sorteoId);
        if (tiene + cantidad > sorteo.getMaxPorPersona()) {
            throw new Conflicto("Puedes tener hasta " + sorteo.getMaxPorPersona() + " números en este sorteo");
        }
        long sinPagar = boletoRepository.contarReservasSinPagar(usuario.getId());
        if (sinPagar + cantidad > maxSinPagar) {
            throw new Conflicto("Tienes demasiados números reservados sin pagar (máximo " + maxSinPagar
                    + "). Reporta tu pago o espera a que venzan");
        }

        List<Boleto> elegidos = pedidos != null
                ? bloquearElegidos(sorteo, pedidos)
                : elegirAlAzar(sorteoId, cantidad);

        LocalDateTime ahora = LocalDateTime.now(reloj);
        for (Boleto b : elegidos) {
            b.setEstado(Boleto.Estado.RESERVADO);
            b.setUsuario(usuario);
            b.setFechaCompra(ahora);
        }
        boletoRepository.saveAll(elegidos);

        List<CompraResponseDTO.Item> items = elegidos.stream()
                .map(b -> new CompraResponseDTO.Item(b.getId(), b.getNumero())).toList();
        BigDecimal total = sorteo.getPrecioPorNumero().multiply(BigDecimal.valueOf(elegidos.size()));
        LocalDateTime expira = ahora.plusMinutes(minutosReserva);
        String numeros = elegidos.stream().map(b -> String.valueOf(b.getNumero())).collect(Collectors.joining(", "));
        String mensaje = (elegidos.size() == 1 ? "Tu número " + numeros + " está reservado" : "Tus números " + numeros + " están reservados")
                + " por " + minutosReserva + " minutos. Paga S/ " + total + " por Yape o Plin y reporta tu código de operación.";
        Boleto primero = elegidos.get(0);
        return new CompraResponseDTO(primero.getId(), primero.getNumero(), sorteo.getTitulo(),
                sorteo.getPrecioPorNumero(), items, total, expira, mensaje);
    }

    private List<Boleto> elegirAlAzar(Long sorteoId, int cantidad) {
        List<Boleto> libres = boletoRepository.elegirDisponiblesAlAzar(sorteoId, cantidad);
        if (libres.isEmpty()) {
            throw new Conflicto("Ya no quedan números disponibles en este sorteo");
        }
        if (libres.size() < cantidad) {
            throw new Conflicto("Solo quedan " + libres.size() + " números disponibles en este sorteo");
        }
        return libres;
    }

    private List<Boleto> bloquearElegidos(Sorteo sorteo, List<Integer> pedidos) {
        List<Integer> ordenados = pedidos.stream().sorted().toList();
        for (Integer n : ordenados) {
            if (n == null || n < 0 || n >= sorteo.getTotalNumeros()) {
                throw new ReglaNegocio("El número " + n + " no existe en este sorteo");
            }
        }
        Map<Integer, Boleto> porNumero = boletoRepository.bloquearNumeros(sorteo.getId(), ordenados).stream()
                .collect(Collectors.toMap(Boleto::getNumero, b -> b));
        List<Boleto> resultado = new ArrayList<>();
        for (Integer n : ordenados) {
            Boleto b = porNumero.get(n);
            if (b == null) {
                throw new ReglaNegocio("El número " + n + " no existe en este sorteo");
            }
            if (b.getEstado() != Boleto.Estado.DISPONIBLE) {
                throw new Conflicto("El número " + n + " ya no está disponible");
            }
            resultado.add(b);
        }
        return resultado;
    }

    // ------------------------------------------------------------------ pago del cliente

    /** Un mismo código de operación para varios números de la misma persona. */
    @Transactional
    public List<BoletoDTO> reportarPago(String correoUsuario, List<Long> boletoIds, String codigoCrudo) {
        String codigo = normalizarCodigo(codigoCrudo);
        Set<Long> ids = new LinkedHashSet<>(boletoIds);
        List<Boleto> boletos = bloquearDelUsuario(correoUsuario, ids);

        // Un mismo código no puede servir a otra persona (ni a otros números fuera de esta lista).
        // El bloqueo por código evita que dos peticiones simultáneas lo reporten a la vez.
        boletoRepository.bloquearCodigo(codigo);
        if (boletoRepository.existsByCodigoPagoAndIdNotIn(codigo, ids)) {
            throw new Conflicto("Ese código de operación ya fue reportado en otra compra");
        }

        LocalDateTime ahora = LocalDateTime.now(reloj);
        for (Boleto b : boletos) {
            if (b.getEstado() != Boleto.Estado.RESERVADO || b.getCodigoPago() != null) {
                throw new Conflicto("El número " + b.getNumero() + " no está reservado o ya tiene un pago reportado");
            }
            b.setCodigoPago(codigo);
            b.setFechaReporte(ahora);
        }
        boletoRepository.saveAll(boletos);
        auditoriaService.registrar(correoUsuario, "PAGO_REPORTADO",
                "boletos " + ids + " código " + codigo);
        return aDtos(boletos);
    }

    @Transactional
    public List<BoletoDTO> guardarComprobante(String correoUsuario, List<Long> boletoIds, MultipartFile archivo) {
        Set<Long> ids = new LinkedHashSet<>(boletoIds);
        List<Boleto> boletos = bloquearDelUsuario(correoUsuario, ids);
        for (Boleto b : boletos) {
            if (b.getEstado() != Boleto.Estado.RESERVADO) {
                throw new Conflicto("El número " + b.getNumero() + " no está reservado");
            }
        }
        String nombre = almacenImagenes.guardarComprobante(archivo, "voucher");
        Set<String> anteriores = new HashSet<>();
        for (Boleto b : boletos) {
            if (b.getComprobante() != null) {
                anteriores.add(b.getComprobante());
            }
            b.setComprobante(nombre);
        }
        boletoRepository.saveAll(boletos);
        boletoRepository.flush();
        // Borra el archivo anterior solo si ningún otro boleto lo usa
        anteriores.stream().filter(a -> !a.equals(nombre) && !boletoRepository.existsByComprobante(a))
                .forEach(almacenImagenes::borrarComprobante);
        auditoriaService.registrar(correoUsuario, "COMPROBANTE_SUBIDO", "boletos " + ids);
        return aDtos(boletos);
    }

    /** Voucher guardado de un boleto (solo administrador). */
    @Transactional(readOnly = true)
    public Comprobante comprobante(Long boletoId) {
        Boleto b = boletoRepository.findById(boletoId)
                .orElseThrow(() -> new NoEncontrado("Boleto no encontrado con id " + boletoId));
        if (b.getComprobante() == null) {
            throw new NoEncontrado("Este boleto no tiene comprobante");
        }
        return new Comprobante(almacenImagenes.leerComprobante(b.getComprobante()), AlmacenImagenes.tipoMime(b.getComprobante()));
    }

    public record Comprobante(byte[] datos, String tipo) {
    }

    // ------------------------------------------------------------------ pago: administrador

    @Transactional
    public List<BoletoDTO> confirmarPagos(List<Long> boletoIds, String correoAdmin) {
        Set<Long> ids = new LinkedHashSet<>(boletoIds);
        List<Boleto> boletos = bloquearConSorteos(ids);
        for (Boleto b : boletos) {
            exigirSorteoActivo(b);
            if (b.getEstado() != Boleto.Estado.RESERVADO) {
                throw new Conflicto("El número " + b.getNumero() + " no está reservado");
            }
            if (b.getCodigoPago() == null || b.getCodigoPago().isBlank()) {
                throw new Conflicto("El número " + b.getNumero() + " no tiene un código de pago reportado todavía");
            }
        }
        boletos.forEach(b -> b.setEstado(Boleto.Estado.VENDIDO));
        boletoRepository.saveAll(boletos);

        Map<Usuario, List<Boleto>> porPersona = boletos.stream()
                .collect(Collectors.groupingBy(Boleto::getUsuario, LinkedHashMap::new, Collectors.toList()));
        porPersona.forEach(this::notificarPagoConfirmado);

        auditoriaService.registrar(correoAdmin, "PAGO_CONFIRMADO", detalleBoletos(boletos));
        return aDtos(boletos);
    }

    @Transactional
    public List<BoletoDTO> liberarReservas(List<Long> boletoIds, String correoAdmin) {
        Set<Long> ids = new LinkedHashSet<>(boletoIds);
        List<Boleto> boletos = bloquearConSorteos(ids);
        for (Boleto b : boletos) {
            if (b.getEstado() == Boleto.Estado.VENDIDO) {
                throw new Conflicto("No se puede liberar el número " + b.getNumero() + ": ya fue vendido");
            }
            if (b.getEstado() != Boleto.Estado.RESERVADO) {
                throw new Conflicto("El número " + b.getNumero() + " no está reservado");
            }
            exigirSorteoActivo(b);
        }
        String detalle = detalleBoletos(boletos);
        boletos.forEach(Boleto::liberar);
        boletoRepository.saveAll(boletos);
        auditoriaService.registrar(correoAdmin, "RESERVA_LIBERADA", detalle);
        return aDtos(boletos);
    }

    // ------------------------------------------------------------------ apoyo

    /** Bloquea los sorteos (compartido, en orden) y luego los boletos. Falla si alguno no existe. */
    private List<Boleto> bloquearConSorteos(Set<Long> ids) {
        for (Long sorteoId : boletoRepository.sorteosDe(ids)) {
            sorteoRepository.buscarConBloqueoCompartido(sorteoId);
        }
        List<Boleto> boletos = boletoRepository.bloquearPorIds(ids);
        if (boletos.size() != ids.size()) {
            throw new NoEncontrado("Alguno de los boletos no existe");
        }
        return boletos;
    }

    private List<Boleto> bloquearDelUsuario(String correo, Set<Long> ids) {
        List<Boleto> boletos = bloquearConSorteos(ids);
        for (Boleto b : boletos) {
            if (b.getUsuario() == null || !b.getUsuario().getCorreo().equalsIgnoreCase(correo)) {
                throw new Prohibido("Este boleto no te pertenece");
            }
            exigirSorteoActivo(b);
        }
        return boletos;
    }

    private void exigirSorteoActivo(Boleto b) {
        if (b.getSorteo().getEstado() != Sorteo.Estado.ACTIVO) {
            throw new Conflicto("El sorteo \"" + b.getSorteo().getTitulo() + "\" ya no está activo");
        }
    }

    static String normalizarCodigo(String crudo) {
        String codigo = crudo == null ? "" : crudo.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (!CODIGO_VALIDO.matcher(codigo).matches()) {
            throw new ReglaNegocio("El código de operación debe tener entre 6 y 20 letras o números");
        }
        return codigo;
    }

    private String detalleBoletos(List<Boleto> boletos) {
        return boletos.stream().map(b -> "#" + b.getId() + " nº" + b.getNumero() + " (" + b.getSorteo().getTitulo() + ")")
                .collect(Collectors.joining(", "));
    }

    private void notificarPagoConfirmado(Usuario u, List<Boleto> boletos) {
        String numeros = boletos.stream().map(b -> String.valueOf(b.getNumero())).collect(Collectors.joining(", "));
        String titulo = boletos.get(0).getSorteo().getTitulo();
        String cuerpo = "¡Hola " + u.getNombre() + "!\n\n" +
                "Confirmamos tu pago. " + (boletos.size() == 1 ? "Tu número " + numeros + " ya está participando"
                : "Tus números " + numeros + " ya están participando") + " en el sorteo \"" + titulo + "\".\n\n" +
                "Te avisaremos por este correo si resultas ganador. ¡Mucha suerte!";
        emailService.enviar(u.getCorreo(), "Pago confirmado - " + (boletos.size() == 1 ? "número " : "números ") + numeros, cuerpo);
    }

    private BoletoDTO aDto(Boleto b) {
        return BoletoDTO.fromEntity(b, minutosReserva);
    }

    private List<BoletoDTO> aDtos(List<Boleto> boletos) {
        List<BoletoDTO> dtos = boletos.stream().map(this::aDto).toList();
        // En la Lluvia de nombres hay varias posiciones: cada número sabe si salió y en cuál
        Map<Long, Sorteo> lluvias = new LinkedHashMap<>();
        for (Boleto b : boletos) {
            Sorteo s = b.getSorteo();
            if (s != null && s.getModalidad() == Sorteo.Modalidad.LLUVIA && s.getEstado() == Sorteo.Estado.FINALIZADO) {
                lluvias.putIfAbsent(s.getId(), s);
            }
        }
        if (lluvias.isEmpty()) {
            return dtos;
        }
        Map<String, Integer> posiciones = new java.util.HashMap<>();
        for (ResultadoSorteo r : resultadoRepository.deSorteos(lluvias.keySet())) {
            posiciones.put(r.getSorteo().getId() + ":" + r.getNumero(), r.getPosicion());
        }
        for (BoletoDTO dto : dtos) {
            Sorteo s = lluvias.get(dto.getSorteoId());
            if (s == null) {
                continue;
            }
            Integer posicion = posiciones.get(dto.getSorteoId() + ":" + dto.getNumero());
            dto.setPosicion(posicion);
            dto.setGanador(posicion != null && posicion <= s.getCantidadGanadores());
            dto.setSuplente(posicion != null && posicion > s.getCantidadGanadores());
        }
        return dtos;
    }
}
