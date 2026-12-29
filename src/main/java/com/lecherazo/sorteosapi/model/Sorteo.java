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

    // ---- Modalidad de juego ----
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Modalidad modalidad = Modalidad.CLASICO;

    /** Premios: las primeras posiciones del sorteo. En el clásico, siempre 1. */
    @Column(nullable = false)
    private Integer cantidadGanadores = 1;

    /** Posiciones extra del mismo sorteo: reciben un premio solo si otro no se entrega. */
    @Column(nullable = false)
    private Integer suplentes = 0;

    /**
     * La Yapa: posiciones extra del MISMO sorteo, después de los suplentes (solo entre quienes no
     * salieron). Quedan ocultas hasta que el anfitrión las revela al final de la transmisión.
     */
    @Column(nullable = false)
    private Integer yapas = 0;

    @Column(nullable = false)
    private Boolean yapaRevelada = false;

    /** Qué se lleva quien salga en la Yapa. */
    @Column(length = 200)
    private String premioYapa;

    /** Cofre: el nombre del premio de cada puesto, uno por línea (1.º, 2.º...). */
    @Column(columnDefinition = "TEXT")
    private String premiosPuestos;

    /** Los nombres del cofre como lista; vacía si no hay. */
    public java.util.List<String> listaPremiosPuestos() {
        if (premiosPuestos == null || premiosPuestos.isBlank()) {
            return java.util.List.of();
        }
        return java.util.Arrays.stream(premiosPuestos.split("\n")).map(String::trim).toList();
    }

    /** lecherazos-v1 (un ganador) o lecherazos-v2 (varias posiciones). Se fija al cerrar. */
    @Column(nullable = false, length = 20)
    private String algoritmo = "lecherazos-v1";

    /** Cuándo se calculó el resultado; la función en vivo empieza poco después, igual para todos. */
    private LocalDateTime fechaRealizado;

    /** PAGADO (Yape/Plin) o GRATIS (se entra con un alias, un número por persona). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Acceso acceso = Acceso.PAGADO;

    /** Código corto para entrar desde la transmisión: /j/K7XM. */
    @Column(nullable = false, unique = true, length = 8)
    private String codigo;

    public enum Estado {
        ACTIVO, CERRADO, FINALIZADO, CANCELADO
    }

    public enum Metodo {
        VERIFICABLE, MANUAL
    }

    public enum Acceso {
        PAGADO, GRATIS
    }

    public enum Modalidad {
        /** Un ganador, tablero de números. */
        CLASICO,
        /** Varios ganadores y suplentes, con los nombres cayendo en vivo. */
        LLUVIA
    }
}
