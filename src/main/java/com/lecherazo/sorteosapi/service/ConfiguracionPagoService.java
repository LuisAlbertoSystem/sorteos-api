package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.ConfiguracionPagoDTO;
import com.lecherazo.sorteosapi.dto.ConfiguracionPagoUpdateDTO;
import com.lecherazo.sorteosapi.model.ConfiguracionPago;
import com.lecherazo.sorteosapi.repository.ConfiguracionPagoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Service
public class ConfiguracionPagoService {

    private final ConfiguracionPagoRepository repository;

    @Value("${app.upload.dir}")
    private String uploadDir;

    public ConfiguracionPagoService(ConfiguracionPagoRepository repository) {
        this.repository = repository;
    }

    private ConfiguracionPago obtenerOCrear() {
        return repository.findById(1L).orElseGet(() -> {
            ConfiguracionPago nueva = new ConfiguracionPago();
            nueva.setId(1L);
            return repository.save(nueva);
        });
    }

    public ConfiguracionPagoDTO obtener() {
        return ConfiguracionPagoDTO.fromEntity(obtenerOCrear());
    }

    public ConfiguracionPagoDTO actualizar(ConfiguracionPagoUpdateDTO dto) {
        ConfiguracionPago config = obtenerOCrear();
        config.setNumeroYape(dto.getNumeroYape());
        config.setNumeroPlin(dto.getNumeroPlin());
        ConfiguracionPago guardada = repository.save(config);
        return ConfiguracionPagoDTO.fromEntity(guardada);
    }

    public ConfiguracionPagoDTO subirQr(MultipartFile archivo) {
        ConfiguracionPago config = obtenerOCrear();

        try {
            File carpeta = new File(uploadDir);
            if (!carpeta.exists()) {
                carpeta.mkdirs();
            }

            String nombreArchivo = "qr_pago_" + System.currentTimeMillis() + "_" + archivo.getOriginalFilename();
            Path ruta = Paths.get(uploadDir, nombreArchivo);
            Files.copy(archivo.getInputStream(), ruta);

            config.setQrImagenUrl("/uploads/" + nombreArchivo);
            ConfiguracionPago guardada = repository.save(config);
            return ConfiguracionPagoDTO.fromEntity(guardada);

        } catch (IOException e) {
            throw new RuntimeException("Error al guardar el QR: " + e.getMessage());
        }
    }
}