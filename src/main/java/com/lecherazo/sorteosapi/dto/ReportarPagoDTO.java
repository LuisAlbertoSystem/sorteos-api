package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Pago de un solo boleto: {@code POST /api/boletos/{id}/reportar-pago}. */
@Data
public class ReportarPagoDTO {

    @NotBlank(message = "El código de pago es obligatorio")
    @Size(max = 40, message = "El código de operación es demasiado largo")
    private String codigoPago;
}
