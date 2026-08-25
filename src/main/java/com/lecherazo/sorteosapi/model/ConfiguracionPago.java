package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "configuracion_pago")
@Data
public class ConfiguracionPago {

    @Id
    private Long id = 1L; // siempre habrá una sola fila, con id fijo = 1

    private String numeroYape;
    private String numeroPlin;
    private String qrImagenUrl;
}