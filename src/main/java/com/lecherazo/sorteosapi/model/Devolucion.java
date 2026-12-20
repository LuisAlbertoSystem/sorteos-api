package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Dinero a devolver a un cliente por un sorteo cancelado con números ya pagados. */
@Entity
@Table(name = "devoluciones")
@Getter
@Setter
@NoArgsConstructor
public class Devolucion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "sorteo_id", nullable = false)
    private Sorteo sorteo;

    @ManyToOne
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    private Integer numero;
    private BigDecimal monto;
    private String codigoPago;

    @Enumerated(EnumType.STRING)
    private Estado estado;

    private LocalDateTime creada;
    private LocalDateTime realizada;

    public enum Estado {
        PENDIENTE, REALIZADA
    }
}
