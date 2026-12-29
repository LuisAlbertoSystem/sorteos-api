package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Una posición del sorteo verificable: 1..cantidadGanadores son premios y las siguientes,
 * suplentes. La base de datos impide modificarla o borrarla.
 */
@Entity
@Table(name = "resultados_sorteo")
@Getter
@Setter
@NoArgsConstructor
public class ResultadoSorteo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sorteo_id")
    private Sorteo sorteo;

    @Column(nullable = false)
    private Integer posicion;

    @Column(nullable = false)
    private Integer numero;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    /** Índice dentro de la lista que quedaba en ese paso (para recalcularlo). */
    @Column(nullable = false)
    private Integer indice;

    @Column(nullable = false)
    private Integer intentos;
}
