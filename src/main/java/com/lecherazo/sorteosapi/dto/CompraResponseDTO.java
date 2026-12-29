package com.lecherazo.sorteosapi.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
public class CompraResponseDTO {

    @Data
    @AllArgsConstructor
    public static class Item {
        private Long id;
        private Integer numero;
    }

    private Long boletoId;      // el del primer boleto (compatibilidad)
    private Integer numero;     // el del primer boleto (compatibilidad)
    private String sorteoTitulo;
    private BigDecimal monto;   // precio por número
    private List<Item> boletos;
    private BigDecimal total;   // monto total a pagar: precio por la cantidad de números
    private LocalDateTime expiraEn;
    private String mensaje;
}
