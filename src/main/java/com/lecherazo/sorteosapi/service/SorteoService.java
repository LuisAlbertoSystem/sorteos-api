package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.FinalizarSorteoDTO;
import com.lecherazo.sorteosapi.dto.SorteoCreateDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

@Service
public class SorteoService {

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final EmailService emailService;

    @Value("${app.upload.dir}")
    private String uploadDir;

    public SorteoService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository, EmailService emailService) {
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.emailService = emailService;
    }

    public List<SorteoDTO> listarTodos() {
        return sorteoRepository.findAll()
                .stream()
                .map(SorteoDTO::fromEntity)
                .toList();
    }

    public SorteoDTO buscarPorId(Long id) {
        Sorteo sorteo = sorteoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Sorteo no encontrado con id " + id));
        return SorteoDTO.fromEntity(sorteo);
    }

    public SorteoDTO subirImagen(Long id, MultipartFile archivo) {
        Sorteo sorteo = sorteoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Sorteo no encontrado con id " + id));

        try {
            File carpeta = new File(uploadDir);
            if (!carpeta.exists()) {
                carpeta.mkdirs();
            }

            String nombreArchivo = "sorteo_" + id + "_" + System.currentTimeMillis() + "_" + archivo.getOriginalFilename();
            Path ruta = Paths.get(uploadDir, nombreArchivo);
            Files.copy(archivo.getInputStream(), ruta);

            sorteo.setImagenUrl("/uploads/" + nombreArchivo);
            Sorteo actualizado = sorteoRepository.save(sorteo);
            return SorteoDTO.fromEntity(actualizado);

        } catch (IOException e) {
            throw new RuntimeException("Error al guardar la imagen: " + e.getMessage());
        }
    }

    @Transactional
    public SorteoDTO crear(SorteoCreateDTO dto) {
        Sorteo sorteo = new Sorteo();
        sorteo.setTitulo(dto.getTitulo());
        sorteo.setDescripcion(dto.getDescripcion());
        sorteo.setTotalNumeros(dto.getTotalNumeros());
        sorteo.setPrecioPorNumero(dto.getPrecioPorNumero());
        sorteo.setFechaSorteo(dto.getFechaSorteo());
        sorteo.setEstado(Sorteo.Estado.ACTIVO);

        Sorteo guardado = sorteoRepository.save(sorteo);

        // Generar automáticamente todos los boletos del sorteo, DISPONIBLES
        List<Boleto> boletos = new ArrayList<>();
        for (int i = 0; i < dto.getTotalNumeros(); i++) {
            Boleto boleto = new Boleto();
            boleto.setNumero(i);
            boleto.setSorteo(guardado);
            boleto.setEstado(Boleto.Estado.DISPONIBLE);
            boletos.add(boleto);
        }
        boletoRepository.saveAll(boletos);

        return SorteoDTO.fromEntity(guardado);
    }

    @Transactional
    public SorteoDTO finalizar(Long id, FinalizarSorteoDTO dto) {
        Sorteo sorteo = sorteoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Sorteo no encontrado con id " + id));

        if (sorteo.getEstado() == Sorteo.Estado.FINALIZADO) {
            throw new RuntimeException("Este sorteo ya fue finalizado");
        }

        List<Boleto> boletosDelSorteo = boletoRepository.findBySorteoId(id);

        Boleto boletoGanador = boletosDelSorteo.stream()
                .filter(b -> b.getNumero().equals(dto.getNumeroGanador()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException(
                        "El número " + dto.getNumeroGanador() + " no existe en este sorteo"));

        if (boletoGanador.getEstado() != Boleto.Estado.VENDIDO) {
            throw new RuntimeException(
                    "El número " + dto.getNumeroGanador() + " no fue vendido, no puede tener ganador");
        }

        sorteo.setEstado(Sorteo.Estado.FINALIZADO);
        sorteo.setGanador(boletoGanador.getUsuario());

        Sorteo actualizado = sorteoRepository.save(sorteo);

        Usuario ganador = boletoGanador.getUsuario();
        String cuerpo = "¡Felicidades " + ganador.getNombre() + "!\n\n" +
                "Ganaste el sorteo \"" + sorteo.getTitulo() + "\" con el número " + dto.getNumeroGanador() + ".\n\n" +
                "Nos pondremos en contacto contigo pronto para coordinar la entrega de tu premio.";
        emailService.enviar(ganador.getCorreo(), "¡Ganaste el sorteo " + sorteo.getTitulo() + "!", cuerpo);

        return SorteoDTO.fromEntity(actualizado);
    }

    public SorteoDTO actualizar(Long id, SorteoCreateDTO dto) {
        Sorteo sorteo = sorteoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Sorteo no encontrado con id " + id));

        sorteo.setTitulo(dto.getTitulo());
        sorteo.setDescripcion(dto.getDescripcion());
        sorteo.setTotalNumeros(dto.getTotalNumeros());
        sorteo.setPrecioPorNumero(dto.getPrecioPorNumero());
        sorteo.setFechaSorteo(dto.getFechaSorteo());

        Sorteo actualizado = sorteoRepository.save(sorteo);
        return SorteoDTO.fromEntity(actualizado);
    }

    public void eliminar(Long id) {
        if (!sorteoRepository.existsById(id)) {
            throw new RuntimeException("Sorteo no encontrado con id " + id);
        }
        sorteoRepository.deleteById(id);
    }
}