package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "sorteos")
@Getter
@Setter
@NoArgsConstructor
public class Sorteo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String titulo;

    @Column(length = 4000)
    private String descripcion;

    private String premio;

    @Column(length = 10000)
    private String bases;

    @Column(nullable = false)
    private Integer totalNumeros;

    @Column(nullable = false)
    private BigDecimal precioPorNumero;

    @Column(nullable = false)
    private Integer maxPorPersona = 10;

    /** Fecha anunciada del sorteo. */
    private LocalDateTime fechaSorteo;

    private String imagenUrl;

    @Enumerated(EnumType.STRING)
    private Estado estado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Metodo metodo = Metodo.VERIFICABLE;

    // ---- Datos del cierre y del sorteo verificable (algoritmo lecherazos-v1) ----
    private LocalDateTime fechaCierre;
    private Long rondaFaro;
    private LocalDateTime rondaFaroFecha;
    @Column(length = 64)
    private String hashParticipantes;
    @Column(length = 64)
    private String aleatoriedad;
    @Column(length = 200)
    private String firma;
    private Integer intentos;
    private Integer indiceGanador;
    private Integer numeroGanador;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ganador_id")
    private Usuario ganador;

    public enum Estado {
        ACTIVO, CERRADO, FINALIZADO, CANCELADO
    }

    public enum Metodo {
        VERIFICABLE, MANUAL
    }
}
