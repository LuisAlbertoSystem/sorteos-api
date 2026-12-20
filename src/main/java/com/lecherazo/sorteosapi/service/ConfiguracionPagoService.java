package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.ConfiguracionPagoDTO;
import com.lecherazo.sorteosapi.dto.ConfiguracionPagoUpdateDTO;
import com.lecherazo.sorteosapi.model.ConfiguracionPago;
import com.lecherazo.sorteosapi.repository.ConfiguracionPagoRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ConfiguracionPagoService {

    private final ConfiguracionPagoRepository repository;
    private final AlmacenImagenes almacenImagenes;

    public ConfiguracionPagoService(ConfiguracionPagoRepository repository, AlmacenImagenes almacenImagenes) {
        this.repository = repository;
        this.almacenImagenes = almacenImagenes;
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
        config.setNumeroYape(limpiar(dto.getNumeroYape()));
        config.setNumeroPlin(limpiar(dto.getNumeroPlin()));
        config.setNumeroWhatsapp(limpiar(dto.getNumeroWhatsapp()));
        return ConfiguracionPagoDTO.fromEntity(repository.save(config));
    }

    public ConfiguracionPagoDTO subirQr(MultipartFile archivo) {
        ConfiguracionPago config = obtenerOCrear();
        config.setQrImagenUrl(almacenImagenes.guardar(archivo, "qr_pago"));
        return ConfiguracionPagoDTO.fromEntity(repository.save(config));
    }

    private String limpiar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.replaceAll("[^0-9A-Za-z]", "");
    }
}
