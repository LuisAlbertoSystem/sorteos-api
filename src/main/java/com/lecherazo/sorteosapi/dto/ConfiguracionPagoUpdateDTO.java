package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ConfiguracionPagoUpdateDTO {
    @Size(max = 40, message = "El número de Yape es demasiado largo")
    private String numeroYape;
    @Size(max = 40, message = "El número de Plin es demasiado largo")
    private String numeroPlin;
    @Size(max = 40, message = "El número de WhatsApp es demasiado largo")
    private String numeroWhatsapp;
}
