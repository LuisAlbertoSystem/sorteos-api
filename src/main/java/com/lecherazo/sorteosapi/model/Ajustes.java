package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Una sola fila (id = 1): la transmisión en vivo y los interruptores de cada función. */
@Entity
@Table(name = "ajustes")
@Getter
@Setter
@NoArgsConstructor
public class Ajustes {

    @Id
    private Integer id = 1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sorteo_en_antena")
    private Sorteo sorteoEnAntena;

    private boolean qrVisible = true;
    private boolean sonido = true;
    private boolean voz = true;
    private boolean animaciones = true;
    /** La pantalla muestra «pausa técnica». No toca resultados. */
    private boolean pausa = false;
    /** Pantalla fija de emergencia y sin cierres automáticos. Los sorteos ya cerrados siguen su curso. */
    private boolean emergencia = false;
    @Column(length = 140)
    private String mensajePausa;
    @Column(length = 255)
    private String urlPublica;
    /** AUTO (según la fecha en Lima), NINGUNO o un tema fijo. */
    @Column(nullable = false, length = 20)
    private String tema = "AUTO";
    private LocalDateTime temaHasta;
    @Column(length = 80)
    private String temaTexto;
    /** La pantalla vuelve a mostrar la función desde este instante (ms UTC). */
    private Long repetirDesdeMs;

    private boolean juegoClasico = true;
    private boolean juegoLluvia = true;
    private boolean salasGratis = true;
    /** Cobro con un proveedor oficial: apagado mientras no haya credenciales verificadas. */
    private boolean pagosAutomaticos = false;
    private boolean experimental = false;

    private LocalDateTime actualizado;
}
