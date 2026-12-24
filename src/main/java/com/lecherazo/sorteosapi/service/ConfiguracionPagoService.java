package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.ConfiguracionPagoDTO;
import com.lecherazo.sorteosapi.dto.ConfiguracionPagoUpdateDTO;
import com.lecherazo.sorteosapi.model.ConfiguracionPago;
import com.lecherazo.sorteosapi.repository.ConfiguracionPagoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ConfiguracionPagoService {

    private final ConfiguracionPagoRepository repository;
    private final AlmacenImagenes almacenImagenes;
    private final AuditoriaService auditoriaService;
    private final int minutosReserva;
    private final int maxSinPagar;

    public ConfiguracionPagoService(ConfiguracionPagoRepository repository, AlmacenImagenes almacenImagenes,
                                    AuditoriaService auditoriaService,
                                    @Value("${app.reserva.minutos-expiracion:60}") int minutosReserva,
                                    @Value("${app.reserva.max-sin-pagar:10}") int maxSinPagar) {
        this.repository = repository;
        this.almacenImagenes = almacenImagenes;
        this.auditoriaService = auditoriaService;
        this.minutosReserva = minutosReserva;
        this.maxSinPagar = maxSinPagar;
    }

    private ConfiguracionPago obtenerOCrear() {
        return repository.findById(1L).orElseGet(() -> {
            ConfiguracionPago nueva = new ConfiguracionPago();
            nueva.setId(1L);
            return repository.save(nueva);
        });
    }

    @Transactional
    public ConfiguracionPagoDTO obtener() {
        return aDto(obtenerOCrear());
    }

    @Transactional
    public ConfiguracionPagoDTO actualizar(ConfiguracionPagoUpdateDTO dto, String correoAdmin) {
        ConfiguracionPago config = obtenerOCrear();
        config.setNumeroYape(limpiar(dto.getNumeroYape()));
        config.setNumeroPlin(limpiar(dto.getNumeroPlin()));
        config.setNumeroWhatsapp(limpiar(dto.getNumeroWhatsapp()));
        ConfiguracionPagoDTO resultado = aDto(repository.save(config));
        auditoriaService.registrar(correoAdmin, "CONFIGURACION_ACTUALIZADA", "datos de pago actualizados");
        return resultado;
    }

    @Transactional
    public ConfiguracionPagoDTO subirQr(MultipartFile archivo, String correoAdmin) {
        ConfiguracionPago config = obtenerOCrear();
        config.setQrImagenUrl(almacenImagenes.guardar(archivo, "qr_pago"));
        ConfiguracionPagoDTO resultado = aDto(repository.save(config));
        auditoriaService.registrar(correoAdmin, "QR_ACTUALIZADO", "nuevo QR de pago");
        return resultado;
    }

    private ConfiguracionPagoDTO aDto(ConfiguracionPago c) {
        return ConfiguracionPagoDTO.fromEntity(c, minutosReserva, maxSinPagar);
    }

    private String limpiar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.replaceAll("[^0-9A-Za-z]", "");
    }
}
