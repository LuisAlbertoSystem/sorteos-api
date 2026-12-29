package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.FinalizarSorteoDTO;
import com.lecherazo.sorteosapi.dto.MapaDTO;
import com.lecherazo.sorteosapi.dto.ResultadoDTO;
import com.lecherazo.sorteosapi.dto.SorteoCreateDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO.Conteos;
import com.lecherazo.sorteosapi.dto.TableroDTO;
import com.lecherazo.sorteosapi.dto.VerificacionDTO;
import com.lecherazo.sorteosapi.envivo.AjustesService;
import com.lecherazo.sorteosapi.envivo.EnVivoDTO;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.exception.ReglaNegocio;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.ResultadoSorteo;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.ResultadoSorteoRepository;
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
    static final int GANADORES_LLUVIA_DEFECTO = 3;
    static final int SUPLENTES_LLUVIA_DEFECTO = 2;

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final EmailService emailService;
    private final AlmacenImagenes almacenImagenes;
    private final AuditoriaService auditoriaService;
    private final Clock reloj;
    private final ConteosSorteo conteos;
    private final ResultadoSorteoRepository resultadoRepository;
    private final AjustesService ajustes;
    private org.springframework.context.ApplicationEventPublisher eventos;

    @org.springframework.beans.factory.annotation.Autowired
    void eventos(org.springframework.context.ApplicationEventPublisher eventos) {
        this.eventos = eventos;
    }

    private void avisar(Long id) {
        if (eventos != null) {
            eventos.publishEvent(new com.lecherazo.sorteosapi.sala.SorteoCambiado(id));
        }
    }
    private static final String LETRAS_CODIGO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final java.security.SecureRandom azar = new java.security.SecureRandom();

    public SorteoService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                         EmailService emailService, AlmacenImagenes almacenImagenes,
                         AuditoriaService auditoriaService, Clock reloj, ConteosSorteo conteos,
                         ResultadoSorteoRepository resultadoRepository, AjustesService ajustes) {
        this.ajustes = ajustes;
        this.resultadoRepository = resultadoRepository;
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
        SorteoDTO dto = SorteoDTO.fromEntity(s, conteos.de(id));
        dto.setResultados(resultadosPublicos(s));
        return dto;
    }

    @Transactional(readOnly = true)
    public SorteoDTO porCodigo(String codigo) {
        String c = codigo == null ? "" : codigo.trim().toUpperCase(java.util.Locale.ROOT);
        Sorteo s = sorteoRepository.buscarPorCodigo(c)
                .orElseThrow(() -> new NoEncontrado("No hay ninguna sala con el código " + c));
        return SorteoDTO.fromEntity(s, conteos.de(s.getId()));
    }

    /** Premios y suplentes con el nombre abreviado; vacío mientras el sorteo no termina. */
    @Transactional(readOnly = true)
    public List<ResultadoDTO> resultadosPublicos(Sorteo s) {
        if (s.getEstado() != Sorteo.Estado.FINALIZADO) {
            return List.of();
        }
        if (s.getModalidad() != Sorteo.Modalidad.LLUVIA) {
            return s.getGanador() == null || s.getNumeroGanador() == null ? List.of()
                    : List.of(new ResultadoDTO(1, s.getNumeroGanador(), SorteoDTO.nombrePublico(s.getGanador()), true));
        }
        int fin = s.getCantidadGanadores() + s.getSuplentes();
        return resultadoRepository.delSorteo(s.getId()).stream()
                .filter(r -> r.getPosicion() <= fin)
                .map(r -> new ResultadoDTO(r.getPosicion(), r.getNumero(),
                        SorteoDTO.nombrePublico(r.getUsuario()), r.getPosicion() <= s.getCantidadGanadores()))
                .toList();
    }

    /** La Yapa: vacía hasta que el anfitrión la revela. */
    @Transactional(readOnly = true)
    public List<ResultadoDTO> yapaPublica(Sorteo s) {
        if (s.getEstado() != Sorteo.Estado.FINALIZADO || !Boolean.TRUE.equals(s.getYapaRevelada())
                || s.getModalidad() != Sorteo.Modalidad.LLUVIA) {
            return List.of();
        }
        int fin = s.getCantidadGanadores() + s.getSuplentes();
        return resultadoRepository.delSorteo(s.getId()).stream()
                .filter(r -> r.getPosicion() > fin)
                .map(r -> new ResultadoDTO(r.getPosicion(), r.getNumero(), SorteoDTO.nombrePublico(r.getUsuario()), true))
                .toList();
    }

    /** Muro de ganadores: los últimos sorteos terminados, con premios y Yapa revelada. */
    @Transactional(readOnly = true)
    public List<com.lecherazo.sorteosapi.dto.GanadoresDTO> ganadores(int limite) {
        int n = Math.max(1, Math.min(limite, 48));
        return sorteoRepository.ultimosFinalizados(org.springframework.data.domain.PageRequest.of(0, n)).stream()
                .map(s -> new com.lecherazo.sorteosapi.dto.GanadoresDTO(s.getId(), s.getTitulo(), s.getPremio(),
                        s.getAcceso().name(), s.getModalidad().name(), s.getFechaRealizado(),
                        s.getMetodo() == Sorteo.Metodo.VERIFICABLE, s.listaPremiosPuestos(), s.getPremioYapa(),
                        resultadosPublicos(s).stream().filter(ResultadoDTO::premio).toList(), yapaPublica(s)))
                .toList();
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
        v.setAlgoritmo(s.getAlgoritmo() != null ? s.getAlgoritmo() : AlgoritmoLecherazos.NOMBRE);
        v.setModalidad(s.getModalidad().name());
        v.setCantidadGanadores(s.getCantidadGanadores());
        v.setSuplentes(s.getSuplentes());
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
        if (s.getEstado() == Sorteo.Estado.FINALIZADO && AlgoritmoLecherazos.NOMBRE_V2.equals(s.getAlgoritmo())) {
            int fin = Boolean.TRUE.equals(s.getYapaRevelada()) ? Integer.MAX_VALUE : s.getCantidadGanadores() + s.getSuplentes();
            v.setPosiciones(resultadoRepository.delSorteo(id).stream()
                    .filter(r -> r.getPosicion() <= fin)
                    .map(r -> new VerificacionDTO.Posicion(r.getPosicion(), r.getNumero(), r.getIndice(), r.getIntentos()))
                    .toList());
        }
        return v;
    }

    // ------------------------------------------------------------------ administración

    @Transactional
    public SorteoDTO crear(SorteoCreateDTO dto, String correoAdmin) {
        validarTotal(dto.getTotalNumeros());

        Sorteo sorteo = new Sorteo();
        copiarDatos(sorteo, dto);
        aplicarModalidad(sorteo, dto);
        sorteo.setMaxPorPersona(dto.getMaxPorPersona() != null ? dto.getMaxPorPersona() : MAX_POR_PERSONA_DEFECTO);
        aplicarAcceso(sorteo, dto);
        exigirHabilitado(sorteo);
        sorteo.setCodigo(codigoNuevo());
        sorteo.setEstado(Sorteo.Estado.ACTIVO);
        sorteo.setMetodo(Sorteo.Metodo.VERIFICABLE);

        Sorteo guardado = sorteoRepository.save(sorteo);
        avisar(guardado.getId());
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

        boolean cambiaPrecio = sorteo.getAcceso() == Sorteo.Acceso.PAGADO
                && !"GRATIS".equals(dto.getAcceso())
                && sorteo.getPrecioPorNumero().compareTo(dto.getPrecioPorNumero()) != 0;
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

        Sorteo.Modalidad modalidadAntes = sorteo.getModalidad();
        int ganadoresAntes = sorteo.getCantidadGanadores();
        int suplentesAntes = sorteo.getSuplentes();
        copiarDatos(sorteo, dto);
        aplicarModalidad(sorteo, dto);
        boolean cambiaJuego = sorteo.getModalidad() != modalidadAntes
                || sorteo.getCantidadGanadores() != ganadoresAntes || sorteo.getSuplentes() != suplentesAntes;
        if (cambiaJuego && boletoRepository.contarOcupados(id) > 0) {
            throw new Conflicto("No puedes cambiar la modalidad ni los premios: ya hay números reservados o vendidos");
        }
        if (dto.getMaxPorPersona() != null) {
            sorteo.setMaxPorPersona(dto.getMaxPorPersona());
        }
        Sorteo.Acceso accesoAntes = sorteo.getAcceso();
        aplicarAcceso(sorteo, dto);
        if (sorteo.getAcceso() != accesoAntes && boletoRepository.contarOcupados(id) > 0) {
            throw new Conflicto("No puedes cambiar entre gratis y de pago: ya hay números ocupados");
        }
        Sorteo guardado = sorteoRepository.save(sorteo);
        avisar(guardado.getId());
        auditoriaService.registrar(correoAdmin, "SORTEO_EDITADO", id + " " + guardado.getTitulo());
        return SorteoDTO.fromEntity(guardado, conteos.de(id));
    }

    @Transactional
    public SorteoDTO subirImagen(Long id, MultipartFile archivo, String correoAdmin) {
        Sorteo sorteo = buscarEntidad(id);
        sorteo.setImagenUrl(almacenImagenes.guardar(archivo, "sorteo_" + id));
        Sorteo guardado = sorteoRepository.save(sorteo);
        avisar(guardado.getId());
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
        avisar(id);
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
        // En una sala gratuita en vivo se espera menos: igual es una ronda futura que nadie conoce
        long espera = sorteo.getAcceso() == Sorteo.Acceso.GRATIS ? 30 : 60;
        long ronda = AlgoritmoLecherazos.rondaDesdeInstante(reloj.instant().plusSeconds(espera));
        // El algoritmo se fija aquí y ya no cambia: v2 saca varias posiciones de un mismo sorteo
        boolean lluvia = sorteo.getModalidad() == Sorteo.Modalidad.LLUVIA;
        sorteo.setAlgoritmo(lluvia ? AlgoritmoLecherazos.NOMBRE_V2 : AlgoritmoLecherazos.NOMBRE);
        sorteo.setHashParticipantes(lluvia ? AlgoritmoLecherazos.hashParticipantesV2(id, numeros)
                : AlgoritmoLecherazos.hashParticipantes(id, numeros));
        sorteo.setRondaFaro(ronda);
        sorteo.setRondaFaroFecha(LocalDateTime.ofInstant(AlgoritmoLecherazos.instanteDeRonda(ronda), reloj.getZone()));
        sorteo.setFechaCierre(ahora);
        sorteo.setMetodo(Sorteo.Metodo.VERIFICABLE);
        sorteo.setEstado(Sorteo.Estado.CERRADO);
        Sorteo guardado = sorteoRepository.save(sorteo);
        avisar(guardado.getId());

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
        if (sorteo.getModalidad() == Sorteo.Modalidad.LLUVIA) {
            throw new Conflicto("La Lluvia de nombres solo se sortea con el faro: cierra las ventas y espera la señal");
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
        avisar(guardado.getId());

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
        return sorteoRepository.bloquearParaCambiar(id)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + id));
    }

    private void validarTotal(Integer total) {
        if (total == null || total < 1 || total > MAX_NUMEROS) {
            throw new ReglaNegocio("El total de números debe estar entre 1 y " + MAX_NUMEROS);
        }
    }

    /**
     * El clásico tiene siempre un ganador. La Lluvia de nombres, varios premios y suplentes
     * (por defecto 3 y 2). Si no se envía la modalidad, se conserva la actual.
     */
    private void aplicarModalidad(Sorteo sorteo, SorteoCreateDTO dto) {
        Sorteo.Modalidad modalidad = dto.getModalidad() != null ? Sorteo.Modalidad.valueOf(dto.getModalidad())
                : sorteo.getModalidad() != null ? sorteo.getModalidad() : Sorteo.Modalidad.CLASICO;
        boolean eraLluvia = sorteo.getModalidad() == Sorteo.Modalidad.LLUVIA;
        sorteo.setModalidad(modalidad);
        if (modalidad == Sorteo.Modalidad.CLASICO) {
            sorteo.setCantidadGanadores(1);
            sorteo.setSuplentes(0);
            sorteo.setYapas(0);
            return;
        }
        if (dto.getYapas() != null) {
            sorteo.setYapas(dto.getYapas());
        }
        if (dto.getPremioYapa() != null) {
            sorteo.setPremioYapa(dto.getPremioYapa().isBlank() ? null : dto.getPremioYapa().trim());
        }
        if (dto.getPremiosPuestos() != null) {
            List<String> limpios = dto.getPremiosPuestos().stream()
                    .map(p -> p == null ? "" : p.replace("\n", " ").trim()).toList();
            int ultimo = limpios.size();
            while (ultimo > 0 && limpios.get(ultimo - 1).isEmpty()) {
                ultimo--;
            }
            sorteo.setPremiosPuestos(ultimo == 0 ? null : String.join("\n", limpios.subList(0, ultimo)));
        }
        if (dto.getCantidadGanadores() != null) {
            sorteo.setCantidadGanadores(dto.getCantidadGanadores());
        } else if (!eraLluvia) {
            sorteo.setCantidadGanadores(GANADORES_LLUVIA_DEFECTO);
        }
        if (dto.getSuplentes() != null) {
            sorteo.setSuplentes(dto.getSuplentes());
        } else if (!eraLluvia) {
            sorteo.setSuplentes(SUPLENTES_LLUVIA_DEFECTO);
        }
        if (sorteo.getCantidadGanadores() > sorteo.getTotalNumeros()) {
            throw new ReglaNegocio("No puede haber más premios (" + sorteo.getCantidadGanadores()
                    + ") que números (" + sorteo.getTotalNumeros() + ")");
        }
    }

    /** Una sala nueva con los mismos datos, lista para la siguiente partida. */
    @Transactional
    public SorteoDTO duplicar(Long id, String correoAdmin) {
        Sorteo o = buscarEntidad(id);
        Sorteo n = new Sorteo();
        n.setTitulo(o.getTitulo());
        n.setDescripcion(o.getDescripcion());
        n.setPremio(o.getPremio());
        n.setBases(o.getBases());
        n.setImagenUrl(o.getImagenUrl());
        n.setTotalNumeros(o.getTotalNumeros());
        n.setPrecioPorNumero(o.getPrecioPorNumero());
        n.setMaxPorPersona(o.getMaxPorPersona());
        n.setModalidad(o.getModalidad());
        n.setCantidadGanadores(o.getCantidadGanadores());
        n.setSuplentes(o.getSuplentes());
        n.setYapas(o.getYapas());
        n.setPremioYapa(o.getPremioYapa());
        n.setPremiosPuestos(o.getPremiosPuestos());
        n.setAcceso(o.getAcceso());
        n.setEstado(Sorteo.Estado.ACTIVO);
        n.setMetodo(Sorteo.Metodo.VERIFICABLE);
        n.setCodigo(codigoNuevo());
        exigirHabilitado(n);
        Sorteo guardado = sorteoRepository.save(n);
        boletoRepository.crearNumeros(guardado.getId(), 0, guardado.getTotalNumeros());
        auditoriaService.registrar(correoAdmin, "SORTEO_DUPLICADO", id + " -> " + guardado.getId());
        return SorteoDTO.fromEntity(guardado, new Conteos(0, 0, guardado.getTotalNumeros()));
    }

    /** GRATIS: precio 0 y un número por persona. PAGADO: precio mayor a 0. */
    private void aplicarAcceso(Sorteo sorteo, SorteoCreateDTO dto) {
        if (dto.getAcceso() != null) {
            sorteo.setAcceso(Sorteo.Acceso.valueOf(dto.getAcceso()));
        }
        if (sorteo.getAcceso() == Sorteo.Acceso.GRATIS) {
            sorteo.setPrecioPorNumero(BigDecimal.ZERO.setScale(2));
            sorteo.setMaxPorPersona(1);
        } else if (sorteo.getPrecioPorNumero().signum() <= 0) {
            throw new ReglaNegocio("El precio debe ser mayor a 0 en un sorteo de pago");
        }
    }

    private void exigirHabilitado(Sorteo s) {
        EnVivoDTO a = ajustes.publico();
        if (s.getModalidad() == Sorteo.Modalidad.LLUVIA && !a.juegoLluvia()
                || s.getModalidad() == Sorteo.Modalidad.CLASICO && !a.juegoClasico()) {
            throw new Conflicto("Esa modalidad está desactivada en los ajustes");
        }
        if (s.getAcceso() == Sorteo.Acceso.GRATIS && !a.salasGratis()) {
            throw new Conflicto("Las salas gratuitas están desactivadas en los ajustes");
        }
    }

    private String codigoNuevo() {
        for (int largo = 4; largo <= 8; largo++) {
            for (int intento = 0; intento < 20; intento++) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < largo; i++) {
                    sb.append(LETRAS_CODIGO.charAt(azar.nextInt(LETRAS_CODIGO.length())));
                }
                if (!sorteoRepository.existsByCodigo(sb.toString())) {
                    return sb.toString();
                }
            }
        }
        throw new IllegalStateException("No se pudo generar un código libre");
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
