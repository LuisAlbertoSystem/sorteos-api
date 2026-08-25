package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "sorteos")
@Data
public class Sorteo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String titulo;

    private String descripcion;

    @Column(nullable = false)
    private Integer totalNumeros;

    @Column(nullable = false)
    private BigDecimal precioPorNumero;

    private LocalDateTime fechaSorteo;

    private String imagenUrl;

    @Enumerated(EnumType.STRING)
    private Estado estado;

    @ManyToOne
    @JoinColumn(name = "ganador_id")
    private Usuario ganador;

    @OneToMany(mappedBy = "sorteo")
    private List<Boleto> boletos;

    public enum Estado {
        ACTIVO, FINALIZADO, CANCELADO
    }
}