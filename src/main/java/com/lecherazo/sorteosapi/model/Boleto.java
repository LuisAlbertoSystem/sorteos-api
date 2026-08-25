package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Entity
@Table(name = "boletos")
@Data
public class Boleto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer numero;

    @Enumerated(EnumType.STRING)
    private Estado estado; // DISPONIBLE, RESERVADO, VENDIDO

    private LocalDateTime fechaCompra;

    private String codigoPago;

    @ManyToOne
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @ManyToOne
    @JoinColumn(name = "sorteo_id", nullable = false)
    private Sorteo sorteo;

    public enum Estado {
        DISPONIBLE, RESERVADO, VENDIDO
    }
}