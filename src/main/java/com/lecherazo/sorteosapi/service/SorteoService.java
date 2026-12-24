package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.FinalizarSorteoDTO;
import com.lecherazo.sorteosapi.dto.MapaDTO;
import com.lecherazo.sorteosapi.dto.SorteoCreateDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO.Conteos;
import com.lecherazo.sorteosapi.dto.TableroDTO;
import com.lecherazo.sorteosapi.dto.VerificacionDTO;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.exception.ReglaNegocio;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.verificable.AlgoritmoLecherazos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class SorteoService {

    private static final int MAX_NUMEROS = 100_000;
    private static final int MAX_POR_PERSONA_DEFECTO = 10;

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final EmailService emailService;
    private final AlmacenImagenes almacenImagenes;
    private final AuditoriaService auditoriaService;
    private final Clock reloj;
    private final ConteosSorteo conteos;

    public SorteoService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                         EmailService emailService, AlmacenImagenes almacenImagenes,
                         AuditoriaService auditoriaService, Clock reloj, ConteosSorteo conteos) {
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.emailService = emailService;
        this.almacenImagenes = almacenImagenes;
        this.auditoriaService = auditoriaService;
        this.reloj = reloj;
        this.conteos = conteos;
    }

    // ------------------------------------------------------------------ consultas públicas

    @Transactional(readOnly = true)
    public List<SorteoDTO> listarTodos() {
        Map<Long, Conteos> porSorteo = conteos.deTodos();
        return sorteoRepository.listarConGanador().stream()
                .map(s -> SorteoDTO.fromEntity(s, porSorteo.get(s.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public SorteoDTO buscarPorId(Long id) {
        Sorteo s = sorteoRepository.buscarConGanador(id)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + id));
        return SorteoDTO.fromEntity(s, conteos.de(id));
    }

    /** Números del sorteo con su estado. No incluye datos de los compradores. */
    @Transactional(readOnly = true)
    public List<TableroDTO> tablero(Long id) {
        buscarEntidad(id);
        String estados = boletoRepository.mapaDeEstados(id);
        List<TableroDTO> tablero = new ArrayList<>();
        if (estados != null) {
            for (int i = 0; i < estados.length(); i++) {
                tablero.add(new TableroDTO(i, switch (estados.charAt(i)) {
                    case 'D' -> "DISPONIBLE";
                    case 'R' -> "RESERVADO";
                    default -> "VENDIDO";
                }));
            }
        }
        return tablero;
    }

    @Transactional(readOnly = true)
    public MapaDTO mapa(Long id) {
        Sorteo s = buscarEntidad(id);
        String estados = boletoRepository.mapaDeEstados(id);
        return new MapaDTO(s.getTotalNumeros(), estados == null ? "" : estados);
    }

    @Transactional(readOnly = true)
    public VerificacionDTO verificacion(Long id) {
        Sorteo s = buscarEntidad(id);
        VerificacionDTO v = new VerificacionDTO();
        v.setAlgoritmo(AlgoritmoLecherazos.NOMBRE);
        v.setSorteoId(s.getId());
        v.setEstado(s.getEstado().name());
        v.setMetodo(s.getMetodo().name());
        v.setCadenaFaro(AlgoritmoLecherazos.CADENA_FARO);
        boolean publicable = s.getEstado() == Sorteo.Estado.CERRADO || s.getEstado() == Sorteo.Estado.FINALIZADO;
        v.setNumeros(publicable && s.getHashParticipantes() != null ? boletoRepository.numerosVendidos(id) : List.of());
        v.setHashParticipantes(publicable ? s.getHashParticipantes() : null);
        v.setRondaFaro(publicable ? s.getRondaFaro() : null);
        v.setRondaFaroFecha(publicable ? s.getRondaFaroFecha() : null);
        v.setAleatoriedad(s.getAleatoriedad());
        v.setFirma(s.getFirma());
        v.setIntentos(s.getIntentos());
        v.setIndiceGanador(s.getIndiceGanador());
        v.setNumeroGanador(s.getNumeroGanador());
        return v;
    }

    // ------------------------------------------------------------------ administración

    @Transactional
    public SorteoDTO crear(SorteoCreateDTO dto, String correoAdmin) {
        validarTotal(dto.getTotalNumeros());

        Sorteo sorteo = new Sorteo();
        copiarDatos(sorteo, dto);
        sorteo.setMaxPorPersona(dto.getMaxPorPersona() != null ? dto.getMaxPorPersona() : MAX_POR_PERSONA_DEFECTO);
        sorteo.setEstado(Sorteo.Estado.ACTIVO);
        sorteo.setMetodo(Sorteo.Metodo.VERIFICABLE);

        Sorteo guardado = sorteoRepository.save(sorteo);
        boletoRepository.crearNumeros(guardado.getId(), 0, dto.getTotalNumeros());
        auditoriaService.registrar(correoAdmin, "SORTEO_CREADO", guardado.getId() + " " + guardado.getTitulo());
        return SorteoDTO.fromEntity(guardado, new Conteos(0, 0, dto.getTotalNumeros()));
    }

    @Transactional
    public SorteoDTO actualizar(Long id, SorteoCreateDTO dto, String correoAdmin) {
        Sorteo sorteo = bloquear(id);
        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO) {
            throw new Conflicto("Solo se pueden editar sorteos activos");
        }
        validarTotal(dto.getTotalNumeros());

        boolean cambiaPrecio = sorteo.getPrecioPorNumero().compareTo(dto.getPrecioPorNumero()) != 0;
        if (cambiaPrecio && boletoRepository.contarOcupados(id) > 0) {
            throw new Conflicto("No puedes cambiar el precio: ya hay números reservados o vendidos");
        }

        int actual = sorteo.getTotalNumeros();
        int nuevo = dto.getTotalNumeros();
        if (nuevo > actual) {
            boletoRepository.crearNumeros(id, actual, nuevo);
        } else if (nuevo < actual) {
            if (boletoRepository.contarOcupadosDesde(id, nuevo) > 0) {
                throw new Conflicto("No puedes bajar a " + nuevo
                        + " números: hay números reservados o vendidos por encima de ese valor");
            }
            boletoRepository.borrarDesdeNumero(id, nuevo);
        }

        copiarDatos(sorteo, dto);
        if (dto.getMaxPorPersona() != null) {
            sorteo.setMaxPorPersona(dto.getMaxPorPersona());
        }
        Sorteo guardado = sorteoRepository.save(sorteo);
        auditoriaService.registrar(correoAdmin, "SORTEO_EDITADO", id + " " + guardado.getTitulo());
        return SorteoDTO.fromEntity(guardado, conteos.de(id));
    }

    @Transactional
    public SorteoDTO subirImagen(Long id, MultipartFile archivo, String correoAdmin) {
        Sorteo sorteo = buscarEntidad(id);
        sorteo.setImagenUrl(almacenImagenes.guardar(archivo, "sorteo_" + id));
        Sorteo guardado = sorteoRepository.save(sorteo);
        auditoriaService.registrar(correoAdmin, "SORTEO_IMAGEN", "sorteo " + id);
        return SorteoDTO.fromEntity(guardado, conteos.de(id));
    }

    @Transactional
    public void eliminar(Long id, String correoAdmin) {
        Sorteo sorteo = bloquear(id);
        if (boletoRepository.contarOcupados(id) > 0) {
            throw new Conflicto("No se puede eliminar: el sorteo tiene números reservados o vendidos");
        }
        boletoRepository.borrarDelSorteo(id);
        sorteoRepository.delete(sorteo);
        auditoriaService.registrar(correoAdmin, "SORTEO_ELIMINADO", "id " + id + " " + sorteo.getTitulo());
    }

    /**
     * Cierra las ventas: libera las reservas sin pagar, congela la lista de participantes
     * (números vendidos), calcula su hash y fija la ronda del faro que decidirá al ganador.
     */
    @Transactional
    public SorteoDTO cerrar(Long id, String correoAdmin) {
        Sorteo sorteo = bloquear(id);
        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO) {
            throw new Conflicto("Solo se pueden cerrar sorteos activos");
        }
        long pendientes = boletoRepository.contarPagosPendientes(id);
        if (pendientes > 0) {
            throw new Conflicto("Confirma o libera los " + pendientes + " pagos pendientes antes de cerrar");
        }
        List<Integer> numeros = boletoRepository.numerosVendidos(id);
        if (numeros.isEmpty()) {
            throw new ReglaNegocio("No hay números vendidos: no se puede cerrar un sorteo sin participantes");
        }

        // Quienes tenían reservas sin pagar reciben un aviso (una sola vez por persona)
        Map<Usuario, List<Integer>> liberados = new HashMap<>();
        for (Boleto b : boletoRepository.listarConUsuarioPorEstado(id, Boleto.Estado.RESERVADO)) {
            liberados.computeIfAbsent(b.getUsuario(), u -> new ArrayList<>()).add(b.getNumero());
        }
        boletoRepository.liberarReservasDelSorteo(id);
        liberados.forEach((u, nums) -> emailService.enviar(u.getCorreo(), "Se cerró el sorteo " + sorteo.getTitulo(),
                "Hola " + u.getNombre() + ",\n\nSe cerraron las ventas del sorteo \"" + sorteo.getTitulo()
                        + "\". Tus números reservados sin pagar (" + nums + ") quedaron libres y no participan."));

        LocalDateTime ahora = LocalDateTime.now(reloj);
        long ronda = AlgoritmoLecherazos.rondaDesdeInstante(reloj.instant().plusSeconds(60));
        sorteo.setHashParticipantes(AlgoritmoLecherazos.hashParticipantes(id, numeros));
        sorteo.setRondaFaro(ronda);
        sorteo.setRondaFaroFecha(LocalDateTime.ofInstant(AlgoritmoLecherazos.instanteDeRonda(ronda), reloj.getZone()));
        sorteo.setFechaCierre(ahora);
        sorteo.setMetodo(Sorteo.Metodo.VERIFICABLE);
        sorteo.setEstado(Sorteo.Estado.CERRADO);
        Sorteo guardado = sorteoRepository.save(sorteo);

        auditoriaService.registrar(correoAdmin, "SORTEO_CERRADO", id + " " + sorteo.getTitulo() + ": " + numeros.size()
                + " participantes, ronda " + ronda + ", hash " + sorteo.getHashParticipantes());
        return SorteoDTO.fromEntity(guardado, conteos.de(id));
    }

    /** Modo manual: el administrador indica el número ganador. Desde ACTIVO o CERRADO. */
    @Transactional
    public SorteoDTO finalizarManual(Long id, FinalizarSorteoDTO dto, String correoAdmin) {
        Sorteo sorteo = bloquear(id);
        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO && sorteo.getEstado() != Sorteo.Estado.CERRADO) {
            throw new Conflicto("Solo se pueden finalizar sorteos activos o cerrados");
        }
        Boleto boletoGanador = boletoRepository.buscarConUsuario(id, dto.getNumeroGanador()).orElse(null);
        if (boletoGanador == null) {
            // Puede ser un número libre (sin usuario) o inexistente
            if (dto.getNumeroGanador() < 0 || dto.getNumeroGanador() >= sorteo.getTotalNumeros()) {
                throw new ReglaNegocio("El número " + dto.getNumeroGanador() + " no existe en este sorteo");
            }
            throw new ReglaNegocio("El número " + dto.getNumeroGanador() + " no fue vendido, no puede tener ganador");
        }
        if (boletoGanador.getEstado() != Boleto.Estado.VENDIDO) {
            throw new ReglaNegocio("El número " + dto.getNumeroGanador() + " no fue vendido, no puede tener ganador");
        }

        Usuario ganador = boletoGanador.getUsuario();
        sorteo.setEstado(Sorteo.Estado.FINALIZADO);
        sorteo.setMetodo(Sorteo.Metodo.MANUAL);
        sorteo.setGanador(ganador);
        sorteo.setNumeroGanador(dto.getNumeroGanador());
        Sorteo guardado = sorteoRepository.save(sorteo);

        avisarGanador(ganador, sorteo.getTitulo(), dto.getNumeroGanador());
        auditoriaService.registrar(correoAdmin, "SORTEO_FINALIZADO",
                id + " " + sorteo.getTitulo() + " ganador nº " + dto.getNumeroGanador() + " (manual)");
        return SorteoDTO.fromEntity(guardado, conteos.de(id));
    }

    void avisarGanador(Usuario ganador, String titulo, int numero) {
        String cuerpo = "¡Felicidades " + ganador.getNombre() + "!\n\n" +
                "Ganaste el sorteo \"" + titulo + "\" con el número " + numero + ".\n\n" +
                "Nos pondremos en contacto contigo pronto para coordinar la entrega de tu premio.";
        emailService.enviar(ganador.getCorreo(), "¡Ganaste el sorteo " + titulo + "!", cuerpo);
    }

    // ------------------------------------------------------------------ apoyo

    Sorteo buscarEntidad(Long id) {
        return sorteoRepository.findById(id)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + id));
    }

    private Sorteo bloquear(Long id) {
        return sorteoRepository.buscarConBloqueoExclusivo(id)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + id));
    }

    private void validarTotal(Integer total) {
        if (total == null || total < 1 || total > MAX_NUMEROS) {
            throw new ReglaNegocio("El total de números debe estar entre 1 y " + MAX_NUMEROS);
        }
    }

    private void copiarDatos(Sorteo sorteo, SorteoCreateDTO dto) {
        sorteo.setTitulo(dto.getTitulo().trim());
        sorteo.setDescripcion(dto.getDescripcion());
        sorteo.setPremio(dto.getPremio());
        sorteo.setBases(dto.getBases());
        sorteo.setTotalNumeros(dto.getTotalNumeros());
        sorteo.setPrecioPorNumero(dto.getPrecioPorNumero().setScale(2, java.math.RoundingMode.HALF_UP));
        sorteo.setFechaSorteo(dto.getFechaSorteo());
    }
}
