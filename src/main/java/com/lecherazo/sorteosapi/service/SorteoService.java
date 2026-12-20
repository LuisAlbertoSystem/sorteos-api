package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.FinalizarSorteoDTO;
import com.lecherazo.sorteosapi.dto.SorteoCreateDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.dto.TableroDTO;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class SorteoService {

    private static final Logger log = LoggerFactory.getLogger(SorteoService.class);
    private static final int MAX_NUMEROS = 100_000;

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final EmailService emailService;
    private final AlmacenImagenes almacenImagenes;

    public SorteoService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                         EmailService emailService, AlmacenImagenes almacenImagenes) {
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.emailService = emailService;
        this.almacenImagenes = almacenImagenes;
    }

    public List<SorteoDTO> listarTodos() {
        return sorteoRepository.findAll().stream().map(SorteoDTO::fromEntity).toList();
    }

    public SorteoDTO buscarPorId(Long id) {
        return SorteoDTO.fromEntity(buscarEntidad(id));
    }

    /** Números del sorteo con su estado. No incluye datos de los compradores. */
    public List<TableroDTO> tablero(Long id) {
        buscarEntidad(id);
        return boletoRepository.findBySorteoId(id).stream()
                .sorted(Comparator.comparing(Boleto::getNumero))
                .map(b -> new TableroDTO(b.getNumero(), b.getEstado().name()))
                .toList();
    }

    public SorteoDTO subirImagen(Long id, MultipartFile archivo) {
        Sorteo sorteo = buscarEntidad(id);
        sorteo.setImagenUrl(almacenImagenes.guardar(archivo, "sorteo_" + id));
        return SorteoDTO.fromEntity(sorteoRepository.save(sorteo));
    }

    @Transactional
    public SorteoDTO crear(SorteoCreateDTO dto) {
        validarTotal(dto.getTotalNumeros());

        Sorteo sorteo = new Sorteo();
        sorteo.setTitulo(dto.getTitulo());
        sorteo.setDescripcion(dto.getDescripcion());
        sorteo.setTotalNumeros(dto.getTotalNumeros());
        sorteo.setPrecioPorNumero(dto.getPrecioPorNumero());
        sorteo.setFechaSorteo(dto.getFechaSorteo());
        sorteo.setEstado(Sorteo.Estado.ACTIVO);

        Sorteo guardado = sorteoRepository.save(sorteo);
        boletoRepository.saveAll(crearBoletos(guardado, 0, dto.getTotalNumeros()));

        return SorteoDTO.fromEntity(guardado);
    }

    @Transactional
    public SorteoDTO actualizar(Long id, SorteoCreateDTO dto) {
        Sorteo sorteo = buscarEntidad(id);
        if (sorteo.getEstado() == Sorteo.Estado.FINALIZADO) {
            throw new RuntimeException("No se puede editar un sorteo finalizado");
        }
        validarTotal(dto.getTotalNumeros());

        int actual = sorteo.getTotalNumeros();
        int nuevo = dto.getTotalNumeros();

        if (nuevo > actual) {
            boletoRepository.saveAll(crearBoletos(sorteo, actual, nuevo));
        } else if (nuevo < actual) {
            List<Boleto> sobrantes = boletoRepository.findBySorteoId(id).stream()
                    .filter(b -> b.getNumero() >= nuevo)
                    .toList();
            boolean hayComprometidos = sobrantes.stream().anyMatch(b -> b.getEstado() != Boleto.Estado.DISPONIBLE);
            if (hayComprometidos) {
                throw new RuntimeException("No puedes bajar a " + nuevo
                        + " números: hay números reservados o vendidos por encima de ese valor");
            }
            boletoRepository.deleteAll(sobrantes);
        }

        sorteo.setTitulo(dto.getTitulo());
        sorteo.setDescripcion(dto.getDescripcion());
        sorteo.setTotalNumeros(nuevo);
        sorteo.setPrecioPorNumero(dto.getPrecioPorNumero());
        sorteo.setFechaSorteo(dto.getFechaSorteo());

        return SorteoDTO.fromEntity(sorteoRepository.save(sorteo));
    }

    @Transactional
    public SorteoDTO finalizar(Long id, FinalizarSorteoDTO dto) {
        Sorteo sorteo = buscarEntidad(id);

        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO) {
            throw new RuntimeException("Solo se pueden finalizar sorteos activos");
        }

        Boleto boletoGanador = boletoRepository.findBySorteoId(id).stream()
                .filter(b -> b.getNumero().equals(dto.getNumeroGanador()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException(
                        "El número " + dto.getNumeroGanador() + " no existe en este sorteo"));

        if (boletoGanador.getEstado() != Boleto.Estado.VENDIDO) {
            throw new RuntimeException(
                    "El número " + dto.getNumeroGanador() + " no fue vendido, no puede tener ganador");
        }

        Usuario ganador = boletoGanador.getUsuario();
        sorteo.setEstado(Sorteo.Estado.FINALIZADO);
        sorteo.setGanador(ganador);
        Sorteo actualizado = sorteoRepository.save(sorteo);

        // Un fallo de correo no debe deshacer el resultado del sorteo
        try {
            String cuerpo = "¡Felicidades " + ganador.getNombre() + "!\n\n" +
                    "Ganaste el sorteo \"" + sorteo.getTitulo() + "\" con el número " + dto.getNumeroGanador() + ".\n\n" +
                    "Nos pondremos en contacto contigo pronto para coordinar la entrega de tu premio.";
            emailService.enviar(ganador.getCorreo(), "¡Ganaste el sorteo " + sorteo.getTitulo() + "!", cuerpo);
        } catch (Exception e) {
            log.warn("No se pudo enviar el correo al ganador del sorteo {}: {}", id, e.getMessage());
        }

        return SorteoDTO.fromEntity(actualizado);
    }

    @Transactional
    public void eliminar(Long id) {
        Sorteo sorteo = buscarEntidad(id);

        List<Boleto> boletos = boletoRepository.findBySorteoId(id);
        boolean hayComprometidos = boletos.stream().anyMatch(b -> b.getEstado() != Boleto.Estado.DISPONIBLE);
        if (hayComprometidos) {
            throw new RuntimeException("No se puede eliminar: el sorteo tiene números reservados o vendidos");
        }

        boletoRepository.deleteAll(boletos);
        sorteoRepository.delete(sorteo);
    }

    private Sorteo buscarEntidad(Long id) {
        return sorteoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Sorteo no encontrado con id " + id));
    }

    private void validarTotal(Integer total) {
        if (total == null || total < 1 || total > MAX_NUMEROS) {
            throw new RuntimeException("El total de números debe estar entre 1 y " + MAX_NUMEROS);
        }
    }

    /** Crea boletos DISPONIBLES para los números desde (inclusive) hasta (exclusive). */
    private List<Boleto> crearBoletos(Sorteo sorteo, int desde, int hasta) {
        List<Boleto> boletos = new ArrayList<>();
        for (int i = desde; i < hasta; i++) {
            Boleto b = new Boleto();
            b.setNumero(i);
            b.setSorteo(sorteo);
            b.setEstado(Boleto.Estado.DISPONIBLE);
            boletos.add(b);
        }
        return boletos;
    }
}
