package com.lecherazo.sorteosapi.dto;

import com.lecherazo.sorteosapi.model.ConfiguracionPago;
import lombok.Data;

@Data
public class ConfiguracionPagoDTO {
    private String numeroYape;
    private String numeroPlin;
    private String numeroWhatsapp;
    private String qrImagenUrl;

    public static ConfiguracionPagoDTO fromEntity(ConfiguracionPago c) {
        ConfiguracionPagoDTO dto = new ConfiguracionPagoDTO();
        dto.setNumeroYape(c.getNumeroYape());
        dto.setNumeroPlin(c.getNumeroPlin());
        dto.setNumeroWhatsapp(c.getNumeroWhatsapp());
        dto.setQrImagenUrl(c.getQrImagenUrl());
        return dto;
    }
}
