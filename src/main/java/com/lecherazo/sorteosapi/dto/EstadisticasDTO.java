package com.lecherazo.sorteosapi.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class EstadisticasDTO {
    private long sorteosActivos;
    private long sorteosFinalizados;
    private long numerosVendidos;
    private long numerosDisponibles;
    private long numerosReservados;     // reservados, aún sin código de operación
    private long pagosPorConfirmar;     // con código reportado, esperando tu confirmación
    private long totalUsuarios;
    private BigDecimal ingresosConfirmados;
    private List<SorteoResumen> sorteos;
    private List<DiaResumen> reservasUltimos7Dias;

    @Data
    @AllArgsConstructor
    public static class SorteoResumen {
        private Long id;
        private String titulo;
        private String estado;
        private int total;
        private long vendidos;
        private long reservados;
        private BigDecimal ingresos;
    }

    @Data
    @AllArgsConstructor
    public static class DiaResumen {
        private String dia;
        private long reservas;
    }
}
