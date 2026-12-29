package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "boletos")
@Getter
@Setter
@NoArgsConstructor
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

    /** Cuándo el cliente reportó su código de operación. */
    private LocalDateTime fechaReporte;

    /** Nombre del archivo del voucher (carpeta privada app.comprobantes.dir), o null. */
    private String comprobante;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sorteo_id", nullable = false)
    private Sorteo sorteo;

    public enum Estado {
        DISPONIBLE, RESERVADO, VENDIDO
    }

    /** Vuelve a dejar el número libre y sin rastro del comprador anterior. */
    public void liberar() {
        this.estado = Estado.DISPONIBLE;
        this.usuario = null;
        this.fechaCompra = null;
        this.codigoPago = null;
        this.fechaReporte = null;
        this.comprobante = null;
    }
}
