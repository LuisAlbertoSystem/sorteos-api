package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** Un mismo código de operación para varios números de la misma persona. */
@Data
public class ReportarPagoVariosDTO {

    @NotEmpty(message = "Indica al menos un número")
    @Size(max = 100, message = "No puedes reportar más de 100 números a la vez")
    private List<Long> boletoIds;

    @NotBlank(message = "El código de pago es obligatorio")
    @Size(max = 40, message = "El código de operación es demasiado largo")
    private String codigoPago;
}
